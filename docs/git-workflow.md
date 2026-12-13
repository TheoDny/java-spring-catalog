# Git workflow

Applies when initializing Git, committing, branching, or merging in this repository.
`vue-catalog` and `java-spring-catalog` are separate Git repositories. Run every command from the repository root.

`vue-catalog` uses `master` as the stable line. New repositories use `main`.
Feature work always starts from `develop`, never from the stable line.

## Guardrails

- Commit only on `feature/<short-name>`.
- Merge into `develop` with `--no-ff`.
- Resolve conflicts on the feature branch, then merge into `develop`.
- Update shared branches with `git pull` or `git merge`. Do not rewrite `develop`, `master`, or `main`.

## Feature loop

Do this for each change. Stay in one repository for the whole loop.
Do not reuse a feature branch for a different change.

### 1. Update `develop`

```bash
git checkout develop
git pull
```

Done when: `git branch --show-current` is `develop` and `git status` is clean.

If `develop` does not exist, create it from the stable line (`master` or `main`) and push it once.

### 2. Create the feature branch

Name: `feature/<short-name>`. Use kebab-case that describes the change (`feature/cart-vat`).

```bash
git checkout -b feature/<short-name> develop
```

Done when: `git branch --show-current` is `feature/<short-name>` and it points at current `develop`.

### 3. Commit on that branch

Use [Conventional Commits](https://www.conventionalcommits.org/):

```
<type>(<optional-scope>): <short description>
```

- `type`: `feat`, `fix`, `docs`, `refactor`, `test`, `chore`, `perf`, `ci`, or `build`
- `scope`: optional, the area touched (`cart`, `stock`, `auth`)
- description: imperative, lowercase, no trailing period; say why the change exists
- body: optional, after a blank line, when the subject is not enough

Examples: `feat(cart): apply vat on guest checkout`, `fix(stock): reject negative quantity`

```bash
git add <paths>
git commit -m "<type>(<optional-scope>): <short description>"
```

Done when: every intended file is in conventional-commit messages on `feature/<short-name>`, and `develop` / `master` / `main` are unchanged.

Merge commits created by `git merge --no-ff` keep Git's default merge message.

### 4. Merge into `develop`

Refresh `develop` first. If that merge into the feature branch conflicts, resolve and commit on the feature branch, then continue.

```bash
git checkout develop
git pull
git checkout feature/<short-name>
git merge develop
git checkout develop
git merge --no-ff feature/<short-name>
git branch -d feature/<short-name>
```

Done when: `develop` contains a merge commit whose parents are previous `develop` and the feature branch, `git status` is clean, and the local feature branch is deleted.

If a remote exists, `git push origin develop` after the merge only if it was explicitly asked for.

### 5. Next change

Start again at step 1.

## Branch roles

| Branch | Role |
| --- | --- |
| `master` or `main` | Stable line. Create `develop` from it. |
| `develop` | Integration line. Features start and merge here. |
| `feature/<short-name>` | One change, created from `develop`. |

## First-time setup

Use this only when the directory has no Git repository yet.

```bash
git init -b main
git add .
git commit -m "chore: initial commit"
git checkout -b develop
```

Then continue from step 2 of the feature loop for the first change.
For `vue-catalog`, use `master` instead of `main` if that stable line already exists.
