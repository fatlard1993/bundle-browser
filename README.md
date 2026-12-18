# Bundle Browser

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/bundle-browser"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Right-click a bundle and it opens as a grid, so you can take the one item you want out of the middle instead of unpacking everything sitting on top of it.

![A bundle of string, redstone, bones, feathers and diamonds open as one row, with Empty All under it](screenshots/bundle.jpg)

## The problem

A vanilla bundle hands its items back one at a time, newest first, or the one you scroll to over its tooltip. Getting at something buried in a full bundle means picking through it.

## Usage

**Right-click a bundle that has something in it**, with nothing on your cursor, in your inventory or any container screen. Its contents open in a chest-style grid, next out first, with each item's tooltip on hover.

- **Click an item** and it lands in a free slot of your inventory, and the rest of the bundle stays as it was. It comes out on its own, the way an item you scroll to does, so one free slot is enough wherever it sits in the grid; with none free, it stays on your cursor.
- **Empty All** moves everything into free inventory slots, stopping when your inventory is full.
- **Esc** or your inventory key goes back to the screen you came from.

**By keyboard:** Ctrl+Enter on a bundle's slot is a right-click, so it opens the grid too. Tab and the arrow keys move between the items, the one you are on is lit with its tooltip beside it, and Enter or Space takes it out. The narrator reads each item, its column and row, and that Enter takes it out.

It does nothing in the creative inventory, whose slots are not the server's.

## Setting it up

### Installing

Client-side only, so it works on any server without being installed there. It needs [Fabric API](https://modrinth.com/mod/fabric-api) beside it.

### Development

Installing and building are in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).
