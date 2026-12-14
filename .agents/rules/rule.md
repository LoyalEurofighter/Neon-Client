---
trigger: always_on
description: Enforces plan-first before any user-requested addition and direct commits to Main (no PRs).
---
# Project Rules

## Plan-First Rule
- **Every addition requested by any user** (any user counts, regardless of role or request size) **must first be put into a plan** before creating or modifying code.
- Present the plan clearly (scope, affected files/modules, verification steps) and wait for approval before implementing.

## Direct-to-Main Git Workflow (No PRs)
- **All changes must be committed and pushed directly to the default branch (`Main`).**
- **Do not** create feature branches or open Pull Requests (PRs).
- If a direct push to `Main` is blocked, report the error directly instead of silently opening a PR.

- Keep this file synchronized with `rule.md` at the repository root.
