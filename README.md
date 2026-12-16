# POMForge

POMForge is a desktop app that turns a live web page into a validated Playwright page object. It writes the page object in Java, Python, JavaScript or TypeScript, in the style of your own framework, and checks every locator against the real page before it reaches you.

## Install

Download the installer for your computer from the [Releases page](https://github.com/rakeshkumarpanda/pomforge/releases).

| Computer | File |
|---|---|
| Windows 10 or 11 | `POMForge-<version>-windows-x64.msi` |
| macOS on Apple silicon (M1 to M4) | `POMForge-<version>-macos-arm64.dmg` |
| macOS on Intel | `POMForge-<version>-macos-x64.dmg` |
| Ubuntu, Debian | `POMForge-<version>-linux-x64.deb` |
| Fedora, RHEL | `POMForge-<version>-linux-x64.rpm` |
| Any of the above, no install | `POMForge-<version>-<platform>-portable.zip` |

Java is bundled. You do not need to install it.

The builds are not code signed yet. The first time you open the app:

* Windows may show "Windows protected your PC". Click "More info", then "Run anyway".
* macOS blocks the app the first time. Open System Settings, Privacy and Security, and click "Open Anyway" next to POMForge.
* The Intel Mac build also runs on Apple silicon through Rosetta, if you ever need it.

## First run

1. Open POMForge from the Start menu, Launchpad or your app list.
2. In "1 Page", paste the URL of the page. For a page behind a login, add a Playwright storage state file. It is read on your computer only and never sent anywhere.
3. In "2 Your framework", pick the output language. Add one or two of your existing page objects as samples, and POMForge copies their package, base class, naming suffixes, wait helper and step annotations.
4. In "3 Output and AI", pick the AI option. "Offline" needs no account and costs nothing. "Claude" and "Local or OpenAI-compatible server" give better field names. Set keys under File, AI settings. Keys stay in memory and are never written to disk.
5. Click Generate. Review the elements on the screenshot, rename fields, switch locators, untick what you do not want, then click "Apply review changes" and "Save files".

POMForge uses Chrome or Edge if one is installed. If neither is found, it downloads a browser once.

## What you get

* A page object with a primary and a backup locator for each element. Every locator passed three checks: it matches exactly one element, the element is visible, and it still matches after two reloads.
* A smoke test in your test framework (JUnit 5, TestNG, pytest or @playwright/test).
* `pomforge-report.md` with the confidence score and notes for each element.
* `pomforge-style.json`, the style learned from your samples, so the next page matches.

## Check an existing page object

After a run, choose File, "Check an existing page object against this page". POMForge finds every locator in the file, tests each one against the page, and proposes a validated replacement for any that no longer match. It saves the fixes as a separate `.fixed` copy. Your original file is never changed.

## Use it in CI

Each install also contains a `pomforge-cli` program for pipelines:

```
pomforge-cli --url https://example.com/login --lang typescript --out ./pages --provider offline
```

Run `pomforge-cli --help` for all options. For Claude, set the key in the `POMFORGE_API_KEY` environment variable.

## Your data

* Settings and the AI name cache live in `~/.pomforge`. File, "Clear local data" removes them.
* Before anything is sent to an AI provider, emails, phone numbers, card numbers, tokens and keys are masked in the page text and covered in the screenshot. Input values are never sent.
* The Offline option sends nothing over the network.

## Build from source

You need JDK 17 or newer and Maven.

```
mvn verify                    # unit tests
mvn verify -Pbrowser-tests    # also runs the browser tests
java packaging/TrimDriver.java target/package/driver-bundle-*.jar mac-arm64   # or linux, mac, win32_x64
packaging/jpackage.sh dmg target/installer                                    # or app-image, msi, deb, rpm
```

## Releasing

Raise the version in `pom.xml`, add `docs/release-notes/v<version>.md`, and merge to main. The Release workflow sees a version with no release yet, runs the tests, builds the installers on every OS and publishes them on the Releases page.

## Licence

Apache License 2.0. See [LICENSE](LICENSE).
