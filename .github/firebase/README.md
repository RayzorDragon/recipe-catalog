# Placeholder Firebase config

The real `google-services.json` and `GoogleService-Info.plist` are git-ignored
(see [docs/sign-in-setup.md](../../docs/sign-in-setup.md)). CI writes them with
[`write-firebase-config.sh`](../scripts/write-firebase-config.sh): from the
`GOOGLE_SERVICES_JSON` and `GOOGLE_SERVICE_INFO_PLIST` secrets when they are
set, otherwise from these placeholders.

The placeholders hold no real project, so the apps build, start and show
recipes, but signing in fails. That is enough for the tests and Maestro flows,
which never sign in, and it lets pull requests without access to secrets
(forks, Dependabot) build too.

The iOS `API_KEY` is made up, but keeps the shape of a real one (39 characters,
starting with "A"): Firebase Messaging checks that when the app starts, and the
app crashes if it's wrong.
