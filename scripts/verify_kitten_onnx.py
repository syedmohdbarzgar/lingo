"""Feed the downloaded Kitten archive through ONNX Runtime with the app's own recipe.

Why this exists: the app's text front end (`KittenPhonemizer`, `KittenTokens`, `KittenAudio`) is
tested against the archive's dictionary values, but the **recipe** — which ids the graph receives,
which style row, how the durations trim the waveform — can only be checked by running the graph. This
script runs it on a desktop the way `OnnxKittenVoice` will on a phone, and prints the numbers that
would expose a wrong recipe: token count, waveform length, the audio's RMS and peak.

It uses the archive's `g2p-cmu_misaki_us.json` for phonemes — the same dictionary the app reads — so a
mismatch here is a bug in the app's Kotlin, not in misaki's lexicon.

    python scripts/verify_kitten_onnx.py [archive.zip] [--text "Hello there."]

Needs `onnxruntime` and `numpy` (pip install onnxruntime numpy). Not part of the build: it proves the
recipe, it does not ship.
"""
from __future__ import annotations

import argparse
import io
import json
import re
import sys
import zipfile

import numpy as np

DIGITS = "zero one two three four five six seven eight nine".split()
PIECES = re.compile(r"(\d+)|([a-z][a-z'’\-]*)|(.)")
START, END = 0, 10
MAX_PHON = 350


def phonemize(text: str, lexicon: dict[str, str], vocab: dict[str, int]) -> tuple[str, list[str]]:
    """The app's rules: dictionary words joined by a space, marks attached, unknown words reported."""
    said, skipped, out, space = [], [], [], False
    for digits, letters, other in PIECES.findall(text.lower()):
        if digits:
            words = [DIGITS[int(d)] for d in digits]
        elif letters:
            words = [letters.strip("'-")]
        else:
            if other.strip() and other in vocab and out:
                out.append(other)
                space = True
            continue
        for word in words:
            if not word:
                continue
            ps = lexicon.get(word)
            if ps is None and word.endswith("'s") and lexicon.get(word[:-2]):
                stem = lexicon[word[:-2]]
                ps = stem + ("s" if stem[-1] in "ptkfθ" else "ᵻz" if stem[-1] in "szʃʒʧʤ" else "z")
            if ps is None:
                skipped.append(word)
                continue
            if out and space:
                out.append(" ")
            out.append(ps)
            space = True
            said.append(word)
    raw = "".join(out)
    return "".join(c for c in raw if c in vocab), skipped


def tokens_of(phonemes: str, vocab: dict[str, int]) -> np.ndarray:
    ids = []
    for ch in phonemes:
        if ch in vocab:
            ids.append(vocab[ch])
        elif ch in "()" and "," in vocab:
            ids.append(vocab[","])
    return np.array([[START] + ids + [END, START]], dtype=np.int64)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("archive", nargs="?", default="models/kitten-tts-2-pico.zip")
    parser.add_argument("--text", default="Hello there, this is Kitten TTS 2 Pico.")
    parser.add_argument("--voice", default="eleanor")
    parser.add_argument("--speed", type=float, default=0.75)
    parser.add_argument("--out", default="build/kittenref/preview.wav")
    args = parser.parse_args()

    # The phoneme report is IPA, and a Windows console is not UTF-8 by default.
    sys.stdout.reconfigure(encoding="utf-8")

    import onnxruntime as ort

    with zipfile.ZipFile(args.archive) as archive:
        names = archive.namelist()
        config = json.loads(archive.read("config.json"))
        vocab = json.loads(archive.read("vocab.json"))
        lexicon = json.loads(archive.read("g2p-cmu_misaki_us.json"))
        graph = next(n for n in names if n.endswith("_en.onnx"))
        with np.load(io.BytesIO(archive.read("voices_en.npz"))) as pack:
            style_pack = pack[args.voice].astype(np.float32)
        wav_bytes = archive.read(graph)
        print(f"model {config.get('name')} graph {graph} style {style_pack.shape}")

    phonemes, skipped = phonemize(args.text, lexicon, vocab)
    if len(phonemes) > MAX_PHON:
        print(f"! {len(phonemes)} phonemes is over the training limit ({MAX_PHON})", file=sys.stderr)
    tokens = tokens_of(phonemes, vocab)
    style = style_pack[min(tokens.shape[1] - 1, style_pack.shape[0] - 1)][None]

    session = ort.InferenceSession(wav_bytes, providers=["CPUExecutionProvider"])
    wav, durations = session.run(None, {
        "input_ids": tokens,
        "style": style.astype(np.float32),
        "speed": np.array([args.speed], dtype=np.float32),
    })
    wav = np.clip(wav.astype(np.float32), -1, 1)

    # The app's trim: the first chunk keeps its onset, the end token's frames are cut.
    durations = np.ravel(durations)          # the graph returns one frame count per token
    total = max(1, int(durations.sum()))
    spf = max(1, round(len(wav) / total))
    trail = max(0, int(durations[-1]) - 1) * spf
    if trail + spf < len(wav):
        wav = wav[: len(wav) - trail]
    fade = min(120, len(wav) // 8)
    if fade:
        wav[:fade] *= np.linspace(0, 1, fade, dtype=np.float32)
        wav[-fade:] *= np.linspace(1, 0, fade, dtype=np.float32)

    pcm = (np.clip(wav, -1, 1) * 32767).astype(np.int16)
    import wave
    with wave.open(args.out, "wb") as out:
        out.setnchannels(1)
        out.setsampwidth(2)
        out.setframerate(int(config.get("sample_rate", 24000)))
        out.writeframes(pcm.tobytes())

    print(f"phonemes {len(phonemes)}: {phonemes}")
    print(f"tokens {tokens.shape[1]} frames={total}")
    print(f"samples {len(wav)} ({len(wav) / int(config.get('sample_rate', 24000)):.2f}s) "
          f"rms={float(np.sqrt(np.mean(wav ** 2))):.4f} peak={float(np.max(np.abs(wav))):.4f}")
    print(f"unsaid words: {skipped or 'none'}")
    print(f"wrote {args.out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
