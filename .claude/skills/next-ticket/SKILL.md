---
name: next-ticket
description: Pick the next Jira RC ticket that can be built from this repo alone, build it, and open a PR. Finishes a merged ticket first and works on one ticket at a time.
argument-hint: "[RC-<n> | auto]"
disable-model-invocation: true
---

# Next ticket

Build one Jira ticket from project RC from start to an open PR, then stop. The user reviews and merges every PR. With an argument (`/next-ticket RC-<n>`), skip the picking in step 3 and build that ticket, as long as it passes the checks there.

Use the Atlassian connector for Jira. If you don't know the site's cloudId, get it with `getAccessibleAtlassianResources`. Follow CLAUDE.md and `docs/architecture.md` throughout; this skill adds the order of work, not new rules.

## Automatic runs

A scheduled task runs this skill with `auto`, with nobody there to answer (RC-128). The steps are the same, with these differences:

- **Check first, cheaply.** Before anything else, run `git status --short` and `gh pr list --state open`. If the working tree isn't clean or an open PR's branch starts with `RC-`, stop. Most runs end here.
- **Only approved tickets.** In step 3, add `AND labels = auto-ready` to the search. The user gives a ticket that label once its open questions are settled; never add it yourself. A ticket that also has `needs-external` or `needs-human` doesn't qualify.
- **Never ask, never guess.** Where a step says to ask the user, stop and report instead. Small choices with an obvious default are fine; list them in the PR.
- **When a ticket needs a decision after all** (instead of step 4.4), add a comment to the ticket with the question and its options, remove `auto-ready`, and move it back to **To Do**, so it doesn't hold up later runs. Commit unfinished work on its branch without pushing, switch back to `main`, name the branch in the comment, and stop. Don't take another ticket.
- **When checks fail and you can't fix them,** do the same, with what failed in the comment. Never open a PR that hides a failure.
- **Clean up** what you started: emulators, simulators, the server, the Auth Emulator, Postgres and test data. Stop nothing you didn't start.
- If a push is refused or waits for approval, leave it. Don't push another way.

## 1. Finish a merged ticket first

Search for tickets in status **In Review**. For each one, find its PR, which comes from the branch `RC-<n>-…`, with `gh pr list --state all --head <branch>`.

- **PR merged:** check its checks passed. Then run `git switch main && git pull --ff-only` and `git branch -d <branch>`, and move the ticket to **Done**.
- **PR still open:** stop. Name the PR and say it needs review first. Tickets build on each other, so the next one starts from a `main` that has this one merged.
- **PR closed without merging:** stop and ask the user what to do with the ticket.

## 2. Check the starting point

- Stop if any open PR's branch starts with `RC-`. Dependabot `deps:` PRs don't count.
- Stop if the working tree isn't clean, or if a ticket is already **In Progress**. Say which ticket.
- Switch to `main` and pull, so the new branch starts from the latest merge.

## 3. Pick the ticket

Search with:

```
project = RC AND statusCategory = "To Do" AND issuetype != Epic
AND (labels IS EMPTY OR labels NOT IN (needs-external, needs-human))
ORDER BY priority DESC, rank ASC
```

The `labels IS EMPTY` clause is needed because `NOT IN` alone drops tickets with no labels.

Then go down the list in order and take the first ticket whose blockers are all **Done**. A blocker is an issue linked as "is blocked by"; fetch the links with the issue's `issuelinks` field.

Read the whole ticket: summary, description, acceptance criteria, parent epic and links. If the ticket doesn't qualify, skip it and say why in one line. That happens when:

- it needs an outside account, service, key or hosting change;
- it needs a person's design, language skills or decision;
- its acceptance criteria aren't testable.

Suggest the label it should carry (`needs-external` or `needs-human`), but don't change Jira labels yourself. If no ticket qualifies, say so and stop.

Before building, tell the user in one line which ticket you're starting and why it's next.

## 4. Build it

1. Move the ticket to **In Progress**. Create the branch `RC-<n>-short-description` from `main`.
2. Implement it within the ticket's scope. Don't build later tickets early, and don't block them either (CLAUDE.md, "planned pieces").
   - Schema changes go in a new Flyway migration. Never edit a merged one.
   - User-facing text goes in Compose resources.
   - Tests follow ADR 6 and ADR 7: every ViewModel, repository, route and screen you add or change has tests.
3. Verify each acceptance criterion. Run whichever of these checks the change touches:
   - `./gradlew :architecture-test:test`
   - `./gradlew :server:test` (needs Docker)
   - `./gradlew testAndroidHostTest` (every app module)
   - `./gradlew iosSimulatorArm64Test` (every app module)
   - `./gradlew :app:androidApp:assembleDebug`
   - `./gradlew :app:shared:linkDebugFrameworkIosSimulatorArm64`

   For UI changes, also run the app on the Android emulator and the iOS simulator and look at it. If the change alters a user journey, update or add a Maestro flow and run it on both platforms.
4. If you find the ticket needs outside access or an answer only the user can give, stop. Say what is missing, leave the ticket In Progress, and commit nothing.

## 5. Hand it over

1. Commit with the subject `RC-<n> <imperative summary>` and the attribution trailer. Push with `git push -u origin RC-<n>-…`. Any other push asks the user first; never try to avoid that prompt.
2. Open a PR. The body has a short summary and each acceptance criterion with how it was verified. Name anything you didn't verify. End with the PR attribution line.
3. Move the ticket to **In Review**.
4. Report the PR link and what is left unverified, then stop. Never merge, never enable auto-merge, and don't start another ticket in the same run.
