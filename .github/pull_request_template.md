<!--
Open as a draft (`gh pr create --draft`), run `scripts/ci-local.sh`, leave it a draft:
the owner marks it ready, which starts its one CI run.
Title: type(scope): what   — docs/operations/TESTING.md "Commit subjects".
-->

## What and why



## Checklist

- [ ] Labels set (`enhancement` / `bug` / `documentation` / `security`), assignee set
- [ ] `scripts/ci-local.sh` passes on the last commit
- [ ] Behaviour change: a line in [docs/HISTORY.md](../docs/HISTORY.md) under "Unreleased"; `versionName` bumped only to publish ([RELEASE.md](../docs/operations/RELEASE.md))
- [ ] New spoken phrase or command: every language pack has it, with tests (pt-BR, en-US, es-419)
- [ ] New wake word: in `scripts/models.txt` and checked against the model (`scripts/fetch-models.sh`)
- [ ] New app the assistant looks for: declared under `<queries>` in the manifest
- [ ] Tested on a head unit, or says why not
- [ ] Security- or privacy-relevant change recorded in [SECURITY.md](../docs/operations/SECURITY.md)
