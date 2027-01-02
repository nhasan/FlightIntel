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

Prepare guide updates on a documentation branch from `master`. Check
instructions and screenshots against the build intended for production.
Keep the guide PR open until the release is available to the public.
Merging it into `master` publishes the guide.

## Screenshots

Save screenshots in `docs/images/` as WebP files at the device's full resolution.
Use a pair for each screen, such as `airports-nearby.webp` for the light theme
and `airports-nearby-dark.webp` for the dark theme. Material's `#only-light`
and `#only-dark` image links show the one that matches the reader's theme.

```markdown
![The Nearby tab](images/airports-nearby.webp#only-light){ .screenshot }
![The Nearby tab](images/airports-nearby-dark.webp#only-dark){ .screenshot }
```

`.screenshot` shows the image with a frame, up to 320 px wide on phones.
On a wide screen it floats right, with the text flowing around it. Each
`##` section starts below the previous screenshot. Put the images right
after a heading or before the paragraph they illustrate. Clicking a
screenshot opens it full size.

### Taking them

Use a device or an emulator with the app's data installed. Turn on System UI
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

Convert them to WebP without resizing them, which would blur the text. Keep
whichever is smaller: lossless, which suits most screens, or high-quality
lossy, which suits maps:

```sh
for f in *.png; do
  n=${f%.png}
  convert "$f" -strip -define webp:lossless=true "/tmp/$n-ll.webp"
  convert "$f" -strip -quality 92 -define webp:use-sharp-yuv=true "/tmp/$n-q.webp"
  ls -S "/tmp/$n-ll.webp" "/tmp/$n-q.webp" | tail -1 | xargs -I{} cp {} "docs/images/$n.webp"
done
```

When you're done, turn off demo mode:

```sh
adb shell am broadcast -a com.android.systemui.demo -e command exit
```
