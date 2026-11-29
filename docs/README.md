# FlightIntel user guide

This folder holds the user guide published at
<https://nhasan.github.io/FlightIntel/>. It's built with
[MkDocs](https://www.mkdocs.org) and the
[Material theme](https://squidfunk.github.io/mkdocs-material/). This README
isn't part of the site.

## Preview and build

```sh
python3 -m venv .venv
.venv/bin/pip install -r docs/requirements.txt
.venv/bin/mkdocs serve          # preview at http://127.0.0.1:8000, reloads on save
.venv/bin/mkdocs build --strict # what the workflow runs; fails on broken links
```

Run these from the repository root, where `mkdocs.yml` is.

## Publishing

`.github/workflows/docs.yml` builds the site and publishes it to GitHub Pages
on every push to `master` that changes `docs/`, `mkdocs.yml` or the workflow.
In the repository's Pages settings, the source must be **GitHub Actions**.

## Pages

Each page is a Markdown file listed under `nav` in `mkdocs.yml`. Add new pages
there too, or they won't appear in the navigation.

When a change to the app alters a screen, update its page in the same pull
request.

## Screenshots

Screenshots go in `docs/images/` as WebP files, 560 px wide, named after the
screen. Each screen has two: one in the light theme, such as
`airports-nearby.webp`, and one in the dark theme, such as
`airports-nearby-dark.webp`. The page shows the one that matches the reader's
theme, using Material's `#only-light` and `#only-dark` image links:

```markdown
![The Nearby tab](images/airports-nearby.webp#only-light){ .screenshot }
![The Nearby tab](images/airports-nearby-dark.webp#only-dark){ .screenshot }
```

`.screenshot` frames the image at phone size.

### Taking them

Use a phone or an emulator with the app's data installed. Turn on System UI
demo mode, so the status bar shows a fixed time, full battery and no
notifications:

```sh
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1200
adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false
adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 -e fully true
adb shell am broadcast -a com.android.systemui.demo -e command network -e mobile hide
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false
```

Open the screen, then take it in each theme. Switching the theme recreates the
screen, so wait a few seconds before each capture:

```sh
adb shell cmd uimode night no
adb exec-out screencap -p > airports-nearby.png
adb shell cmd uimode night yes
adb exec-out screencap -p > airports-nearby-dark.png
```

Shrink them to 560 px wide, twice the size they're shown at, and convert them
to WebP:

```sh
for f in *.png; do
  convert "$f" -resize 560x -strip -quality 82 "docs/images/${f%.png}.webp"
done
```

When you're done, turn off demo mode:

```sh
adb shell am broadcast -a com.android.systemui.demo -e command exit
```
