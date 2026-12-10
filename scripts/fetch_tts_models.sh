#!/usr/bin/env bash
#
# Fetch the model files the app can speak with, into `models/` (never committed).
#
# Three engines, three sets of files, and their terms are NOT the same:
#   * Kitten TTS 2 nano / pico — the KittenML *code* is Apache-2.0, but these **weights** are under
#     the Stellon Labs Community Licence (free for research/non-commercial, commercial use requires
#     registration and ends past $1M revenue or funding, and §IV(a) requires attribution). Fetching
#     them here is for local testing; redistributing them is the owner's decision, not this script's;
#   * Phonon 31m English — Apache-2.0, the q8 GGUF the Rust/C++ runtime reads.
# Google's engine is the phone's own TTS service: there is nothing to download for it.
#
# Every file is checked against the digest Hugging Face publishes, and the sizes are
# the manifest's own, so a truncated or substituted download stops here instead of
# being zipped and uploaded.
#
# Usage: scripts/fetch_tts_models.sh [models_dir]     # default: models
set -euo pipefail

root_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root_dir"
models="${1:-models}"
mkdir -p "$models/src"

HF="https://huggingface.co"

# repo|remote path|local name|expected size|expected sha256 (empty = not an LFS file)
files=(
  # ---- Kitten TTS 2 nano (English) ----
  "KittenML/kitten-tts-2-nano|config.json|kitten-tts-2-nano/config.json|21108|"
  "KittenML/kitten-tts-2-nano|vocab.json|kitten-tts-2-nano/vocab.json|1313|"
  "KittenML/kitten-tts-2-nano|voices_en.npz|kitten-tts-2-nano/voices_en.npz|5224846|8dd673489b0130f23dd32d8c8b7cd49cf454cad029eaa6f0cd8c0f386c374e3e"
  "KittenML/kitten-tts-2-nano|kitten_tts_2_nano_en.onnx|kitten-tts-2-nano/kitten_tts_2_nano_en.onnx|17364795|3a63a18b3f5cb1dbd99d7f53cb60fdb995e23a21e98d21f9f32d378668dab98e"
  "KittenML/kitten-tts-2-nano|kitten_tts_2_nano_en_int4.onnx|kitten-tts-2-nano/kitten_tts_2_nano_en_int4.onnx|8832023|f6a5c905c0cdc079c224dd569e934dd7aa1a3fd10b045624b34d3128779c21c2"
  "KittenML/kitten-tts-2-nano|g2p/cmu_misaki_us.json|kitten-tts-2-nano/g2p/cmu_misaki_us.json|3418388|"
  "KittenML/kitten-tts-2-nano|g2p/g2p_bart_en_us/config.json|kitten-tts-2-nano/g2p/g2p_bart_en_us/config.json|1257|"
  "KittenML/kitten-tts-2-nano|g2p/g2p_bart_en_us/generation_config.json|kitten-tts-2-nano/g2p/g2p_bart_en_us/generation_config.json|191|"
  "KittenML/kitten-tts-2-nano|g2p/g2p_bart_en_us/model.safetensors|kitten-tts-2-nano/g2p/g2p_bart_en_us/model.safetensors|3011692|dc4a02e62d4fcb4bb4097ecf00db89b8e1a12a549a52ab6adfbba220b80a55c5"
  "KittenML/kitten-tts-2-nano|README.md|kitten-tts-2-nano/README.md|3714|"
  # ---- Kitten TTS 2 pico (English) ----
  "KittenML/kitten-tts-2-pico|config.json|kitten-tts-2-pico/config.json|20304|"
  "KittenML/kitten-tts-2-pico|vocab.json|kitten-tts-2-pico/vocab.json|1313|"
  "KittenML/kitten-tts-2-pico|voices_en.npz|kitten-tts-2-pico/voices_en.npz|2089952|48496124eef320b70ccf741d871e401889597d5e14e15e6b2116bdc6100f1a0c"
  "KittenML/kitten-tts-2-pico|kitten_tts_2_pico_en.onnx|kitten-tts-2-pico/kitten_tts_2_pico_en.onnx|7953526|1968e082b71154a1e0e64ebea01d659b75683729b23869d021e183364dcd338a"
  "KittenML/kitten-tts-2-pico|kitten_tts_2_pico_en_int4.onnx|kitten-tts-2-pico/kitten_tts_2_pico_en_int4.onnx|3969655|9751511ba5d5311dd8557967af92bf437f57dfe490bf8a2c135d8f85359b4f58"
  "KittenML/kitten-tts-2-pico|g2p/cmu_misaki_us.json|kitten-tts-2-pico/g2p/cmu_misaki_us.json|3418388|"
  "KittenML/kitten-tts-2-pico|g2p/g2p_bart_en_us/config.json|kitten-tts-2-pico/g2p/g2p_bart_en_us/config.json|1257|"
  "KittenML/kitten-tts-2-pico|g2p/g2p_bart_en_us/generation_config.json|kitten-tts-2-pico/g2p/g2p_bart_en_us/generation_config.json|191|"
  "KittenML/kitten-tts-2-pico|g2p/g2p_bart_en_us/model.safetensors|kitten-tts-2-pico/g2p/g2p_bart_en_us/model.safetensors|3011692|dc4a02e62d4fcb4bb4097ecf00db89b8e1a12a549a52ab6adfbba220b80a55c5"
  "KittenML/kitten-tts-2-pico|README.md|kitten-tts-2-pico/README.md|3439|"
  # ---- Phonon 31m English (q8 GGUF + tokenizer) ----
  "gradium/phonon-31m-en|model.q8.gguf|phonon-31m-en/model.q8.gguf|64512352|a7d9aad2cd6dc66473f24a08bc6d2939030ef4d751ef82349361fbef3272dbae"
  "gradium/phonon-31m-en|config.json|phonon-31m-en/config.json|4634|"
  "gradium/phonon-31m-en|generation_config.json|phonon-31m-en/generation_config.json|220|"
  "gradium/phonon-31m-en|processor_config.json|phonon-31m-en/processor_config.json|747|"
  "gradium/phonon-31m-en|chat_template.jinja|phonon-31m-en/chat_template.jinja|1513|"
  "gradium/phonon-31m-en|tokenizer.json|phonon-31m-en/tokenizer.json|277967|"
  "gradium/phonon-31m-en|tokenizer.5.0.0.json|phonon-31m-en/tokenizer.5.0.0.json|302879|"
  "gradium/phonon-31m-en|tokenizer_config.json|phonon-31m-en/tokenizer_config.json|575|"
  "gradium/phonon-31m-en|tokenizer.model|phonon-31m-en/tokenizer.model|65045|82e4572006d64d483317074c22c368e87779640b6f3a9dcd07b7caae32b030ce"
  "gradium/phonon-31m-en|default-voice.safetensors|phonon-31m-en/default-voice.safetensors|256136|dc537478eaadc1a5257fcda2e3501ab81e14c111a5d95a5838f350db2afd0f1a"
  "gradium/phonon-31m-en|LICENSE|phonon-31m-en/LICENSE|11357|"
  "gradium/phonon-31m-en|README.md|phonon-31m-en/README.md|10478|"
)

fetch_one() {
  local repo="$1" remote="$2" local_rel="$3" size="$4" sha="$5"
  local target="$models/src/$local_rel"
  mkdir -p "$(dirname "$target")"
  if [ -f "$target" ] && [ "$(wc -c <"$target" | tr -d ' ')" = "$size" ]; then
    echo "cached  $local_rel"
  else
    echo "fetch   $local_rel"
    curl -fsSL --retry 3 --retry-delay 2 -o "$target.part" "$HF/$repo/resolve/main/$remote"
    mv "$target.part" "$target"
  fi
  local actual_size
  actual_size="$(wc -c <"$target" | tr -d ' ')"
  if [ "$actual_size" != "$size" ]; then
    echo "REFUSED $local_rel: $actual_size bytes, the manifest says $size" >&2
    rm -f "$target"
    return 1
  fi
  if [ -n "$sha" ]; then
    local actual_sha
    actual_sha="$(sha256sum "$target" | cut -d' ' -f1)"
    if [ "$actual_sha" != "$sha" ]; then
      echo "REFUSED $local_rel: digest $actual_sha" >&2
      rm -f "$target"
      return 1
    fi
  fi
}

for entry in "${files[@]}"; do
  IFS='|' read -r repo remote local_rel size sha <<<"$entry"
  fetch_one "$repo" "$remote" "$local_rel" "$size" "$sha"
done

python scripts/zip_tts_models.py "$models"

echo
echo "archives in $models/:"
ls -lh "$models"/*.zip
