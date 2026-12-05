# Bundle Browser

A client-side Fabric mod that opens a bundle as a grid, so you can take out any item in it.

![Bundle Browser Screenshot](screenshot.png)

## The Problem

A vanilla bundle hands its items back one at a time, newest first, or the one you scroll to over its tooltip. Getting at something buried in a full bundle means picking through it.

## Usage

**Right-click a bundle that has something in it**, with nothing on your cursor, in your inventory or any container screen. Its contents open in a chest-style grid, next out first, with each item's tooltip on hover.

- **Click an item** and it lands in a free slot of your inventory. The bundle is taken apart down to that item and everything above it goes back in, so you need as many free inventory slots as the item's place in the grid; short of them, whatever came out goes back in.
- **Empty All** moves everything into free inventory slots, stopping when your inventory is full.
- **Esc** or your inventory key goes back to the screen you came from.

It does nothing in the creative inventory, whose slots are not the server's.

## Installing

Client-side only, so it works on any server without being installed there.

## Development

Installing and building are in [DEVELOPMENT.md](DEVELOPMENT.md).

## License

MIT, see [LICENSE](LICENSE).
