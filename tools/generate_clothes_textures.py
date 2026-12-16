"""RETIRED - this no longer matches the mod and its output path does not exist.

Generated textures are not part of MF any more: a layer is a 64x64 PNG drawn by hand into
the folder tree under ``MF/mortal-form/Layers``. The tree itself is the data - see
``Layers/HOW-TO-EDIT.txt`` and ``docs/MF-TEXTURE-LAYERS.md``.

Kept only so the history is not lost. Running it writes to a directory the loader never
reads (``assets/mortal-form/textures/clothes/64``), which was the old tier layout.

---

Generates the placeholder default clothes overlays for Mortal Form.

Output is 64x64 PNGs in the standard player skin layout, transparent where the
player's own skin should show through. They are overlays, not full skins: MF
renders them as a second pass over the player model.

Run from the project root:
    python tools/generate_clothes_textures.py
"""
import os
import struct
import zlib

ROOT = os.path.normpath(os.path.join(os.path.dirname(__file__), ".."))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "mortal-form", "textures", "clothes", "64")


def write_png(path, width, height, pixels):
    raw = bytearray()
    for row in pixels:
        raw.append(0)
        for r, g, b, a in row:
            raw.extend((r, g, b, a))

    def chunk(kind, data):
        return (struct.pack(">I", len(data)) + kind + data
                + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF))

    png = (b"\x89PNG\r\n\x1a\n"
           + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
           + chunk(b"IDAT", zlib.compress(bytes(raw), 9))
           + chunk(b"IEND", b""))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as handle:
        handle.write(png)


class Canvas:
    def __init__(self):
        self.px = [[(0, 0, 0, 0)] * 64 for _ in range(64)]

    def put(self, x, y, color):
        if 0 <= x < 64 and 0 <= y < 64:
            self.px[y][x] = color

    def rect(self, x, y, w, h, color):
        for yy in range(y, y + h):
            for xx in range(x, x + w):
                self.put(xx, yy, color)

    def rows(self, x, y, w, h, color, rows=None):
        """Fills the first `rows` rows of a rect (None = all)."""
        if rows is None:
            rows = h
        self.rect(x, y, w, min(rows, h), color)

    def save(self, relative):
        write_png(os.path.join(ASSETS, relative), 64, 64, self.px)


def side_faces(x, y, w, h, d):
    """Side faces of a box unwrap: (u, v, face_w, face_h) for each face."""
    return [
        (x, y + d, d, h),               # right
        (x + d, y + d, w, h),           # front
        (x + d + w, y + d, d, h),       # left
        (x + d + w + d, y + d, w, h),   # back
    ]


def top_faces(x, y, w, d):
    return [(x + d, y, w, d), (x + d + w, y, w, d)]  # top, bottom


def paint_side_rows(canvas, x, y, w, h, d, color, first_row=0, row_count=None):
    if row_count is None:
        row_count = h - first_row
    for u, v, fw, fh in side_faces(x, y, w, h, d):
        canvas.rows(u, v + first_row, fw, fh - first_row, color, row_count)


def paint_box(canvas, x, y, w, h, d, color):
    for u, v, fw, fh in side_faces(x, y, w, h, d):
        canvas.rect(u, v, fw, fh, color)
    for u, v, fw, fh in top_faces(x, y, w, d):
        canvas.rect(u, v, fw, fh, color)


def shade(color, factor):
    r, g, b, a = color
    return (min(255, int(r * factor)), min(255, int(g * factor)),
            min(255, int(b * factor)), a)


# Player skin layout origins (64x64).
TORSO = (16, 16)
TORSO_OVERLAY = (16, 32)
R_ARM = (40, 16)
R_ARM_OVERLAY = (40, 32)
L_ARM = (32, 48)
L_ARM_OVERLAY = (48, 48)
R_LEG = (0, 16)
R_LEG_OVERLAY = (0, 32)
L_LEG = (16, 48)
L_LEG_OVERLAY = (0, 48)

ARM = (4, 12, 4)
LEG = (4, 12, 4)
TORSO_BOX = (8, 12, 4)


def shirt_and_jeans(canvas):
    shirt = (47, 111, 208, 255)
    shirt_dark = shade(shirt, 0.78)
    shirt_light = shade(shirt, 1.18)
    collar = (232, 238, 247, 255)
    jeans = (43, 58, 92, 255)
    jeans_dark = shade(jeans, 0.75)
    jeans_light = shade(jeans, 1.18)
    shoe = (26, 26, 31, 255)

    # torso base: front/back/sides, top and bottom
    paint_box(canvas, TORSO[0], TORSO[1], *TORSO_BOX, shirt)
    # front detail: collar and button placket
    fu, fv = TORSO[0] + 4, TORSO[1] + 4  # front face: 8 wide x 12 tall
    canvas.rect(fu, fv, 8, 2, collar)
    canvas.rect(fu + 3, fv, 2, 3, collar)
    canvas.rect(fu + 3, fv + 2, 2, 9, shirt_light)
    # side shading
    canvas.rect(TORSO[0], TORSO[1] + 4, 4, 12, shirt_dark)
    canvas.rect(TORSO[0] + 12, TORSO[1] + 4, 4, 12, shirt_dark)
    # back shading band
    canvas.rect(TORSO[0] + 16, TORSO[1] + 4, 8, 2, shirt_light)

    # jacket overlay: slightly raised shirt
    paint_box(canvas, TORSO_OVERLAY[0], TORSO_OVERLAY[1], *TORSO_BOX, shade(shirt, 0.94))
    # open the collar area so the shirt front shows
    canvas.rect(TORSO_OVERLAY[0] + 4, TORSO_OVERLAY[1] + 4, 3, 12, (0, 0, 0, 0))
    canvas.rect(TORSO_OVERLAY[0] + 9, TORSO_OVERLAY[1] + 4, 3, 12, (0, 0, 0, 0))

    # short sleeves: top face + top 5 rows of the side faces, both arms
    for origin, overlay in ((R_ARM, R_ARM_OVERLAY), (L_ARM, L_ARM_OVERLAY)):
        for ox, oy in (origin, overlay):
            canvas.rect(ox + 4, oy, 4, 4, shirt)          # top
            paint_side_rows(canvas, ox, oy, *ARM, shirt, 0, 5)
            # cuff
            for u, v, fw, fh in side_faces(ox, oy, *ARM):
                canvas.rows(u, v + 5, fw, fh - 5, shirt_dark, 1)

    # jeans on both legs, base and overlay
    for origin, overlay in ((R_LEG, R_LEG_OVERLAY), (L_LEG, L_LEG_OVERLAY)):
        for ox, oy in (origin, overlay):
            paint_box(canvas, ox, oy, *LEG, jeans)
            canvas.rect(ox, oy + 4, 4, 12, jeans_dark)       # right face
            canvas.rect(ox + 8, oy + 4, 4, 12, jeans_dark)   # left face
            # seam highlight on front/back
            for u, v, fw, fh in side_faces(ox, oy, *LEG):
                if fw == 4:
                    canvas.rect(u + fw // 2 - 1, v, 2, 1, jeans_light)
            # shoes: bottom two rows
            paint_side_rows(canvas, ox, oy, *LEG, shoe, 10, 2)
            paint_side_rows(canvas, ox, oy, *LEG, shade(shoe, 1.5), 10, 1)
            # bottoms of the feet
            canvas.rect(ox + 8, oy, 4, 4, shoe)

    canvas.save("male/shirt/01.png")


def dress(canvas):
    dress = (210, 71, 111, 255)
    dress_dark = shade(dress, 0.78)
    dress_light = shade(dress, 1.16)
    trim = (243, 199, 214, 255)
    belt = (92, 34, 51, 255)
    shoe = (58, 32, 48, 255)

    # bodice: torso base + jacket overlay
    paint_box(canvas, TORSO[0], TORSO[1], *TORSO_BOX, dress)
    fu, fv = TORSO[0] + 4, TORSO[1] + 4
    canvas.rect(fu, fv, 8, 2, trim)          # neckline trim
    canvas.rect(fu, fv + 9, 8, 2, belt)      # waist belt
    canvas.rect(TORSO[0], TORSO[1] + 4, 4, 12, dress_dark)
    canvas.rect(TORSO[0] + 12, TORSO[1] + 4, 4, 12, dress_dark)

    paint_box(canvas, TORSO_OVERLAY[0], TORSO_OVERLAY[1], *TORSO_BOX, shade(dress, 0.94))
    fu, fv = TORSO_OVERLAY[0] + 4, TORSO_OVERLAY[1] + 4
    canvas.rect(fu, fv, 8, 2, trim)
    canvas.rect(fu, fv + 9, 8, 2, belt)

    # cap sleeves: top face + top 3 rows
    for origin, overlay in ((R_ARM, R_ARM_OVERLAY), (L_ARM, L_ARM_OVERLAY)):
        for ox, oy in (origin, overlay):
            canvas.rect(ox + 4, oy, 4, 4, dress)
            paint_side_rows(canvas, ox, oy, *ARM, dress, 0, 3)
            for u, v, fw, fh in side_faces(ox, oy, *ARM):
                canvas.rows(u, v + 3, fw, fh - 3, trim, 1)

    # skirt: upper half of both legs, base + overlay
    for origin, overlay in ((R_LEG, R_LEG_OVERLAY), (L_LEG, L_LEG_OVERLAY)):
        for ox, oy in (origin, overlay):
            canvas.rect(ox + 4, oy, 4, 4, dress)   # top face (hidden under skirt)
            paint_side_rows(canvas, ox, oy, *LEG, dress, 0, 6)
            # hem trim
            for u, v, fw, fh in side_faces(ox, oy, *LEG):
                canvas.rows(u, v + 5, fw, fh - 5, trim, 1)
            # pleat shading
            canvas.rect(ox, oy + 4, 4, 6, dress_dark)
            canvas.rect(ox + 8, oy + 4, 4, 6, dress_dark)
            # shoes peeking out below bare legs
            paint_side_rows(canvas, ox, oy, *LEG, shoe, 10, 2)
            paint_side_rows(canvas, ox, oy, *LEG, shade(shoe, 1.5), 10, 1)
            canvas.rect(ox + 8, oy, 4, 4, shoe)

    canvas.save("female/dress/01.png")


def main():
    shirt_and_jeans(Canvas())
    dress(Canvas())
    print("wrote clothes textures under", ASSETS)


if __name__ == "__main__":
    main()
