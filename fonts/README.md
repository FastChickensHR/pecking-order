# The lettering a process picture carries

Every picture the drawing command draws carries these files inside it, so that a
reader sees the drawing in our own lettering wherever they open it — in a
browser, in an editor, on a machine that has never installed a font of ours —
and the words sit exactly where the drawing command measured them. Nothing is
fetched when a picture is opened.

| File | What it is |
|---|---|
| `archivo-700.woff2` | Archivo, bold: the process's name, each Phase's name |
| `public-sans-400.woff2` | Public Sans: the words inside every box and on every arrow |
| `public-sans-600.woff2` | Public Sans, semibold: the lane names and the party's name |
| `<face>.json` | the width of every character that face carries, so the command can size a box without a browser |
| `OFL-Archivo.txt`, `OFL-Public-Sans.txt` | the licence both faces are published under |

Each face is cut down to the everyday characters, the punctuation a person
actually types, and the accented letters a name might carry — about nine
kilobytes each instead of a hundred. A picture that needs a character the faces
do not carry is not drawn: the command stops and names the character and the
words it found it in.

The faces are Archivo and Public Sans, as published by the Fontsource project
(`@fontsource/archivo`, `@fontsource/public-sans`), under the SIL Open Font
License.
