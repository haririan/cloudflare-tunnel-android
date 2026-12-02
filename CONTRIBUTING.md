# Contributing

Thanks for helping make Cloudflare Tunnel for Android better!

## Reporting bugs
Open a [bug report](https://github.com/haririan/cloudflare-tunnel-android/issues/new?template=bug_report.yml) with your phone model, Android version, app version and the log from **Logs → Share**. Remove your hostnames from the log if they are private. **Never post a tunnel token or API token.**

## Suggesting features
Use the [feature request](https://github.com/haririan/cloudflare-tunnel-android/issues/new?template=feature_request.yml) form and describe the problem you want to solve.

## Pull requests
1. Fork and create a branch from `main`.
2. Keep changes focused; one feature or fix per PR.
3. Kotlin official code style, Jetpack Compose for UI, no new third-party SDKs without discussion.
4. Run `./gradlew assembleRelease testDebugUnitTest` before pushing. UI changes: commit the updated `docs/screenshots`.
5. Describe what you changed and how you tested it on a device.

## Updating the engine
Run `scripts/build-cloudflared.sh <version>` and bump `ENGINE_VERSION` in `app/build.gradle.kts`.

By contributing you agree that your contribution is licensed under the MIT License.
