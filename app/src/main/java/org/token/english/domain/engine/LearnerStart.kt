package org.token.english.domain.engine

import org.token.english.domain.model.LearningLevel

/**
 * Where a launch should begin, and where a restored install resumes (`v15 §I-8/§I-9`).
 *
 * Auto Backup carries the database and **not** the settings record: `datastore/` is excluded on
 * purpose, because it holds the subscription mirror and a restored entitlement would be a purchase
 * that never happened (`app/src/main/res/xml/data_extraction_rules.xml`). The price of that
 * exclusion is that `isFirstLaunch` does not travel either — it is a missing key on the new phone,
 * and the record therefore reads "first launch" for a learner whose whole history was just
 * restored.
 *
 * Two consequences followed from that, and both are decided here rather than in an Activity:
 *
 * - **The intro.** A learner who restored a hundred finished lessons was greeted with onboarding
 *   again, and the placement test it leads to folds fresh answers into the restored skill meters.
 *   The intro belongs to a *new install*, not to a missing preference key: it is asked only when
 *   the flag says first launch **and** the database holds nothing a learner did.
 * - **The band.** `settings.level` does not travel either, so a restored B2 learner would resume at
 *   the default A1 and the planner would hand them the A1 shelf. The furthest lesson they actually
 *   finished is evidence for the band they were working in, and it is read from the restored
 *   database ([resumeLevel]).
 *
 * What this deliberately does **not** do: invent progress. An install with no learner evidence is a
 * new install whatever its flag says; and a restored learner with no finished lesson keeps the
 * default band rather than a guess.
 */
object LearnerStart {

    /**
     * Whether this launch opens on the intro.
     *
     * [firstLaunchFlag] is the stored preference; [hasLearnerData] is the database's own answer to
     * "has anyone learned anything here". Both are needed: the flag alone re-onboards a restored
     * install, the data alone would ask a brand-new learner to sit an intro they already just saw
     * in the same profile.
     */
    fun needsIntro(firstLaunchFlag: Boolean, hasLearnerData: Boolean): Boolean =
        firstLaunchFlag && !hasLearnerData

    /**
     * The band a restored install resumes at: the furthest level among the lessons the learner has
     * finished, or `null` when nothing is finished (in which case the stored/default band stands).
     *
     * CEFR order is the enum's own order, which [LearnerStartTest] pins — a level enum reordered
     * for display would otherwise silently pick the wrong band.
     */
    fun resumeLevel(completedLevels: Collection<LearningLevel>): LearningLevel? =
        completedLevels.maxOrNull()
}
