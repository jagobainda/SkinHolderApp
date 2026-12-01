# Workflow

Shared task rules are in [general.md](general.md). Do not commit, push or open
a PR unless asked.

## Git

- The default branch is `main`; CI runs on pushes to it and on PRs against it.
  Branch off `main` and open PRs against it.
- Name the branch `<type>/<kebab-description>` in English, using the most
  specific type: `feat`, `fix`, `security`, `chore`, `docs`, `refactor`,
  `perf`, `test`, `ci`, `build`. Example: `fix/login-empty-password`.
- Use conventional commits in English (`type(scope): summary`, `!` for breaking
  changes), describing the change and why it was needed.
- One logical change per PR. Do not bundle unrelated refactors, reformatting of
  untouched files or dependency bumps.
- Dependabot owns dependency and GitHub Actions bumps
  ([dependabot.yml](../.github/dependabot.yml)); do not bump versions in
  feature work. [CODEOWNERS](../.github/CODEOWNERS) requests the maintainer's
  review on build and workflow files.
- Never rewrite published history or force-push a shared branch.
- A PR must pass the CI gates in [build-and-validation.md](build-and-validation.md).
