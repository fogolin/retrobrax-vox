# Waiting on the owner

Decisions and actions only the owner can take. Each gets an `owner-decision`
issue; it comes off this list when the issue closes, and the answer goes into
the matching doc.

---

1. **Create the release signing key and back it up** (before the first
   release). Steps: [operations/RELEASE.md](operations/RELEASE.md#signing).
   Losing it means installed copies can never be updated; keep two offline
   copies. Then fill the GitHub Environment `release`.
2. **Copyright holder.** Files carry `SPDX-License-Identifier:
   GPL-3.0-or-later` but no copyright line. Who holds it: you personally, Bits
   TI, or a Retrobrax company? Add it to the README "License" section once
   decided.
3. **Contributions vs. commercial plans.** GPL lets anyone sell or fork the
   app. Paid features stay yours to sell either way, but to offer them under
   other terms (a closed add-on, a dual license) you must own the copyright of
   everything you ship: either accept no outside code, or ask contributors to
   sign a CLA before merging. Decide before the first outside PR.
4. **Paid / online features: where they live.** A closed module shipped
   inside the GPL app is likely a combined work under the GPL. Options: keep
   them server-side (the app calls an API through `CommandFallback`), or
   dual-license (needs item 3). Worth a lawyer's read before choosing.
5. **Trained wake word (later).** openWakeWord's code is Apache-2.0 but its
   pre-trained models are CC BY-NC-SA (non-commercial); a custom-trained
   "hey vox" needs a training-data licence check. Porcupine needs a paid
   licence for commercial use. The current Vosk grammar approach has no such
   issue.
6. **First run on the unit.** Install the debug APK, run through the on-unit
   checklist ([operations/TESTING.md](operations/TESTING.md#on-the-head-unit)),
   and run `scripts/adb-discovery.sh --keys` once ADB connects (QF001:
   `adb connect <ip>:9876`, [operations/HEAD_UNIT.md](operations/HEAD_UNIT.md#adb)). Share the
   output (read it first). ADB works on the unit since 2026-12-03 (it took
   factory code `77889912`).
7. **Repository settings** (when pushing): Actions enabled, Dependabot alerts
   and security updates on, labels `enhancement`, `bug`, `documentation`,
   `security`, `dependencies`, `owner-decision`.
8. **The new icon, seen and accepted.** The placeholder "V" gave way to the
   brand's Vox icon on 2026-12-26 ([DESIGN.md](DESIGN.md#icon)). Look at it in
   a launcher; a round mask trims the orange stripe.
