# @fastchickenshr/pecking-order

Draws the picture of a process written in [Peck](https://github.com/FastChickensHR/pecking-order/blob/main/docs/peck.md): an SVG with its lettering inside, from the laid-out file that the Java library `com.fastchickenshr:pecking-order` writes.

The layout and the drawing are kept apart. Java reads and checks the process and works out where everything goes; this package only draws, so it runs the same in Node and in a browser and needs nothing at run time.

## A folder of processes

```bash
java -jar pecking-order.jar my-processes --laid-out build/laid-out   # check, fill in each entry, lay out
npx pecking-order-draw build/laid-out my-processes                  # draw each picture
```

Add `--check` to write nothing and fail when a picture is stale, and `--settings <file>` for the catalogue's own colours.

## In code

```ts
import { toSvg } from '@fastchickenshr/pecking-order'
import { drawFile, letteringFrom } from '@fastchickenshr/pecking-order/node'

const svg = toSvg(laidOut, { lettering, colour: { accent: '#0b6e4f' } })
```

`toSvg` takes the laid-out process and the three faces of lettering, as base64. In Node, `letteringFrom(folder)` reads them from their `.woff2` files; the package carries its own in `fonts/`.

## Licence

The code is MIT. The lettering in `fonts/` is Archivo and Public Sans, under the SIL Open Font Licence; its licences are beside it.
