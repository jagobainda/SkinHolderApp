# Maintaining documentation

- The root [AGENTS.md](../AGENTS.md) is the only index: reading conditions and
  links, not copies of rules. Do not add other `AGENTS.md` files.
- One coherent topic per file in `.agents/`. Link instead of copying; the code,
  [libs.versions.toml](../gradle/libs.versions.toml) and the package READMEs
  are the source of truth. Avoid versions and counts that go stale.
- Verify every claim against source, build files and CI before writing it.
- When moving or deleting a file, update inbound links and check that every
  relative link resolves.

## ADRs

Technical decisions that the code does not make obvious are recorded in
[decisions/](decisions/) as `NNNN-kebab-title.md`, numbered sequentially, with
the sections Status, Context, Decision and Consequences, a few lines each.

- Add one when a future agent could plausibly undo the decision because the
  reason is not visible in the code (security trade-offs, rejected
  alternatives, intentional exceptions).
- Do not add one for what the code already says or for ordinary changes.
- Do not rewrite an accepted ADR to change the decision: add a new one and set
  the old one's Status to `Superseded by NNNN`.
- Add the ADR to the Decisions table in [AGENTS.md](../AGENTS.md).
