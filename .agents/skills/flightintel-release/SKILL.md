---
name: flightintel-release
description: Prepare FlightIntel Android releases, review changes since production, publish or promote approved Google Play builds, create GitHub releases, and update the MkDocs user guide and screenshots after a release. Use for FlightIntel release notes, release checks, track changes and post-release documentation.
---

# FlightIntel release

Work in `nhasan/FlightIntel`, Android package `com.nadmm.airports`. Use only the phases requested. A request to review, prepare or document a release grants no permission to ship one. For a full production release include the guide as a completion step.

## Establish scope

- Check the repository, worktree, remote refs and release tags. Use current `origin/master` for a new candidate. Preserve unrelated changes and use a separate clean checkout when needed.
- Identify the previous confirmed production tag and exact target commit. For documentation of an existing release use the preceding production tag and that release's tag. Verify the target against its release record. A merged feature, testing build or uploaded artifact alone does not establish production availability.
- From the repo root run `python3 .agents/skills/flightintel-release/scripts/release_scope.py <previous-production-tag> <target-ref>`. Replace the two revisions, for example with `v26.12.05 v26.12.06`. This local helper lists first-parent commits and changed files. Inspect the actual PRs and diffs for user-visible changes, fixes and affected guide pages. Exclude later work, unrelated local edits and internal-only changes from user-facing notes.
- For a review-only request, report the proposed version, change summary, release readiness and documentation impact. Stop before mutations.

## Prepare the Android build

- In root `build.gradle.kts`, the version name is `YY.MM.xx`. The first two components follow the project's FAA data cycle. The last is a running release number. Confirm the cycle if a transition is unclear. The version code is the digits together, e.g. `26.12.06` gives `261206`. Check existing Play uploads across tracks for conflicts before choosing a new code.
- Use a branch and PR for the version bump. Respect the requested scope for pushing and merging. Build the distribution artifact from the exact merged version commit. Verify the signed bundle's version and package match the intended release.
- Run `./gradlew testDebugUnitTest assembleDebug` and exercise changed screens when possible. Run `./gradlew bundleRelease` with local signing configured. Verify the AAB using `jarsigner -verify`. Record the commit, bundle SHA-256 and matching R8 mapping from `build/outputs/mapping/release/mapping.txt`. Keep the signing configuration and credentials private.
- Before uploading, run `python3 .agents/skills/flightintel-release/scripts/check_notam_dex.py <release.aab> --dexdump <sdk>/build-tools/<version>/dexdump` from the exact build checkout. It checks the minified artifact for the concrete Gson NOTAM model, its constructor and original field names. Investigate failures before shipping. If the parser changes away from reflection, revise the check accordingly.
- Smoke-test the minified build on an emulator or internal testing device. Force a NOTAM refresh for a busy airport and verify meaningful notice IDs, text and dates with no cached-data warning. A debug build alone misses R8 regressions. Record the actual variant tested.
- Draft concise en-US Play notes of at most 500 characters. For GitHub use the recent release style, with **New** and **Fixes** sections as applicable, bold topics, PR numbers and the [user guide](https://nhasan.github.io/FlightIntel/).

## Google Play

- Before any upload or release, establish explicit authorization for the exact version, target track and action. For production include the rollout percentage. If missing, ask with those details together. Suggest 20% for a staged production rollout unless otherwise specified. Testing approval covers only the requested testing track. Change, halt or resume rollouts only when requested.
- Use the configured Android Publisher service account. Keep its credentials outside the checkout and load them through Google's auth library with the Android Publisher scope. Never print, copy or commit key contents or tokens. Keep any gcloud configuration isolated from the user's default login. Do not change store listings, pricing, app content or permissions as part of release work.
- Prefer promotion of the existing verified version code when available. For an authorized new upload, use one Play edit, inspect current track releases, upload the signed AAB and its matching ProGuard/R8 mapping, then update the intended track with release notes and approved status. Preserve other releases as appropriate. Validate before committing. Avoid disrupting any other pending edit.
- On a definite failure discard only the uncommitted edit created for this operation. If commit status is uncertain, check Play before retrying. Confirm the actual track, version, rollout and review status. Report pending review distinctly from availability. Check Android vitals for the released version when data and access are available.

## After each production release

1. Once the version ships to production, use the exact build commit for a lightweight `vYY.MM.xx` tag. For an authorized release workflow, push the tag and create the matching GitHub release marked Latest. Reuse matching records. Stop on a conflicting tag or release and never move a published tag silently.
2. Review the guide for every production release, including staged launches. Keep public documentation aligned with shipped behavior. Defer new features still on branches or testing tracks. For a guide-only request, skip Play mutations, version bumps and release creation.
3. Start a separate documentation branch from current master. Follow `docs/README.md` and `mkdocs.yml` for page structure and screenshots. Update affected instructions, setting names, links and navigation. Base descriptions on the shipped revision even when master has advanced. If nothing user-facing changed, report the review outcome without creating an empty PR.
4. Recapture affected screens in light and dark themes from the matching app version. Prefer an emulator with sample data. Select the intended ADB serial, hide notifications and personal data, and restore theme and demo settings afterward. Use the project's full-resolution paired WebP names and theme-specific links. Inspect both images for legibility and correspondence to the text.
5. Run `mkdocs build --strict` in the docs environment using `docs/requirements.txt`. Inspect changed pages, links and both screenshot variants. Open a focused docs PR when authorized. Changes merged to master trigger `.github/workflows/docs.yml`. Verify the workflow for the merge commit and check the affected pages and images at https://nhasan.github.io/FlightIntel/ before reporting publication.
6. Summarize completed and pending work with version, commit, track, test results, release links, documentation PR and live guide verification as applicable. Distinguish local drafts, merged changes and published results.
