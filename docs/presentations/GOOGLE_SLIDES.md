# Getting this deck into Google Slides, Keynote and Speaker Deck

The deck is `java4shell-explained-and-solved.pptx` (16 slides, 16:9, with speaker notes). The PDF for Speaker Deck
is `java4shell-explained-and-solved.pdf`, and the source is the Marp file `slides.md`.

## Step 0: Get the file

- From a clone: `docs/presentations/java4shell-explained-and-solved.pptx`.
- From GitHub without cloning: open
  [the file on GitHub](https://github.com/wallaceespindola/java4shell-explained-and-solved/blob/main/docs/presentations/java4shell-explained-and-solved.pptx)
  and click **Download raw file**.

## Option 1: Open it as a new Google Slides presentation

1. Go to [Google Slides](https://slides.google.com).
2. Click **Blank presentation**, then **File > Open** (or press Ctrl+O / Cmd+O).
3. Choose the **Upload** tab and drop `java4shell-explained-and-solved.pptx` in.
4. When it opens, use **File > Save as Google Slides** so you edit a native copy, not the PPTX.

## Option 2: Add the slides to a deck you already have

1. Open your existing presentation in Google Slides.
2. Go to **File > Import slides**.
3. Choose the **Upload** tab and select `java4shell-explained-and-solved.pptx`.
4. Pick **All** (or only the slides you want). Leave **Keep original theme** checked so the dark title slides stay as designed.
5. Click **Import slides**. They're added after the slide you have selected.

## Option 3: Through Google Drive

1. Upload `java4shell-explained-and-solved.pptx` to [Google Drive](https://drive.google.com) (**New > File upload**).
2. Right-click the file and choose **Open with > Google Slides**.
3. Use **File > Save as Google Slides** to convert it.

## After importing

- Speaker notes come along: **View > Show speaker notes**.
- The deck uses only Arial and Courier New, so fonts don't get substituted.
- Diagrams are PNG images, so they look the same as in PowerPoint.
- Check the table slide (7) and the code slides (10 to 12) once; row heights and code line wrapping can shift slightly.

## Keynote

Open `java4shell-explained-and-solved.pptx` in Keynote (**File > Open**). Slides and speaker notes come through.

## Speaker Deck

Speaker Deck takes PDF only. Sign in at [speakerdeck.com](https://speakerdeck.com), click **New Deck**, upload
`java4shell-explained-and-solved.pdf`, add a title and description, then publish.

## Rebuilding

```bash
make slides   # Marp PDF plus the editable PPTX from build_pptx.py
```

If Marp cannot find a browser, set `CHROME_PATH` to your Chrome binary. marp-cli waits on stdin when it is not a
terminal, so the Makefile passes `</dev/null`.

## Diagrams

Sources live in `docs/presentations/diagrams/` (Mermaid, rendered with `make diagrams`): `attack-flow-lr`,
`stack-layers`, `triage-lr` and `remediation-flow`. They are left-to-right variants of the canonical diagrams in
`docs/diagrams/`, sized for 16:9 slides.

---

Author: Wallace Espindola, Solution Architect, <wallace.espindola@gmail.com>
LinkedIn: <https://www.linkedin.com/in/wallaceespindola/> | GitHub: <https://github.com/wallaceespindola/>
Repo: <https://github.com/wallaceespindola/java4shell-explained-and-solved>
