# Retrobrax Vox docs

Internal documentation: how the assistant works, how it is tested, released
and secured, what is planned, what waits on the owner, and how the project has
evolved.

---

## Conventions

Adopted 2026-12-02 from the Bits repos (`bits-mslists-mcp`,
`bits-contaazul-mcp`), adapted to an Android/Gradle project.

- **Everything is recorded here.** Findings, decisions and the reasons behind
  them go into the matching doc in the same change as the work. A PR
  description or a chat is never the only copy.
- **Living vs point-in-time.** Guides, `ARCHITECTURE.md`, `operations/`,
  `roadmap/` and `TODO.md` are kept current. `HISTORY.md` only grows.
- **Work items are GitHub issues** in `fogolin/retrobrax-vox`, assigned to the
  owner. A milestone or owner item links its issue.
- **What waits on the owner** is in [TODO.md](TODO.md) (label `owner-decision`).
- **Facts about Android and the head unit** come from developer.android.com,
  the library's own code, or a reading from the unit
  ([operations/HEAD_UNIT.md](operations/HEAD_UNIT.md)), recorded with the source.
- **Pull requests open as drafts**, labelled, assigned to the owner, with
  `type(scope): what` titles; the owner marks them ready
  ([operations/TESTING.md](operations/TESTING.md#the-pr-flow)).
- **Publishing is a deliberate version bump**, never a side effect of a merge
  ([operations/RELEASE.md](operations/RELEASE.md)).
- **Language:** code, comments, docs, commits and issues in English; what the
  driver hears or reads at run time in the active language (pt-BR, en-US, es-419).

## Index

| Doc | What |
| --- | --- |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Pipeline, components, language packs, extension points, decisions |
| [DESIGN.md](DESIGN.md) | How the app looks: Retrobrax Tabula, the looks, the icon |
| [HISTORY.md](HISTORY.md) | What changed, newest first |
| [TODO.md](TODO.md) | Waiting on the owner |
| [roadmap/ROADMAP.md](roadmap/ROADMAP.md) | Milestones |
| [operations/TESTING.md](operations/TESTING.md) | Test suite, CI, commit subjects, PR flow, on-unit checks |
| [operations/RELEASE.md](operations/RELEASE.md) | Versions, the release workflow, signing |
| [operations/SECURITY.md](operations/SECURITY.md) | Privacy, permissions, supply chain |
| [operations/HEAD_UNIT.md](operations/HEAD_UNIT.md) | ADB on the unit, discovery, first run |
| [FINDINGS.md](FINDINGS.md) | What the QF001 unit and its firmware show (ADB, volume, radio, cameras, voice key); shared with other projects for the unit |
