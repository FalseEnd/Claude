"""Generate the coat-specific texture coordinates used by the pet pose renderer.

Run with Python 3, NumPy and Pillow from any directory. The existing painted
atlases are the source of truth. Build time and the Android app do not need Python.
"""

from dataclasses import dataclass
from pathlib import Path

import numpy as np
from PIL import Image


RES = Path(__file__).resolve().parents[1] / "app/src/main/res"
GRID = 32
COATS = 15


@dataclass(frozen=True)
class Painting:
    filename: str
    # Positions in the 320-pixel orange reference cell, ordered by screen height.
    # Other coats share its composition. Their own alpha bounds register each
    # row and account for fuller cheeks, folded ears, longer fur and larger feet.
    rows: tuple
    # Horizontal location of the head (or centre of mass below the head) at
    # those same levels; the central texture column follows the nose.
    centers: tuple
    eye_half_width: float


# Shared semantic levels from crown to ears, eyes, nose, chin, chest, feet.
# Pixel-exact facial landmarks matter more than bounding-box height: e.g. a
# feeding cat's head lies below its back, whereas a seated cat's head is on top.
LEVELS = [2, 6, 12, 15, 17, 21, 25, 30]
PAINTINGS = [
    Painting("cat_coats.png", (.093, .167, .363, .434, .496, .596, .751, .89),
             (.45, .45, .453, .452, .450, .456, .47, .474), .074),
    Painting("cat_playing.webp", (.229, .310, .422, .465, .495, .565, .674, .89),
             (.32, .30, .231, .183, .225, .34, .47, .61), .043),
    Painting("cat_eating.webp", (.229, .471, .792, .855, .865, .871, .88, .89),
             (.56, .35, .316, .315, .313, .316, .323, .325), .072),
    Painting("cat_grooming.webp", (.134, .245, .435, .502, .533, .605, .748, .89),
             (.42, .49, .492, .455, .453, .448, .48, .52), .069),
    Painting("cat_sleeping.webp", (.431, .555, .713, .765, .789, .812, .842, .89),
             (.34, .35, .351, .402, .401, .397, .427, .596), .060),
    Painting("cat_crouch.webp", (.287, .401, .636, .693, .734, .781, .84, .89),
             (.40, .35, .284, .26, .28, .33, .40, .42), .053),
    Painting("cat_low.webp", (.338, .503, .741, .801, .843, .853, .87, .89),
             (.485, .48, .471, .471, .472, .476, .48, .48), .061),
    Painting("cat_lean.webp", (.23, .303, .556, .644, .695, .76, .82, .89),
             (.47, .462, .459, .459, .459, .464, .469, .47), .071),
]


def distribute(samples, start, end, count):
    """Allow both opaque strips and gaps between legs to keep texture samples."""
    x = np.linspace(start, end, 129)
    weights = .45 + .55 * np.interp(x, np.linspace(0, 1, len(samples)), samples)
    cumulative = np.r_[0., np.cumsum((weights[:-1] + weights[1:]) * .5)]
    return np.interp(np.linspace(0, cumulative[-1], count), cumulative, x)


def texture_grid(painting, alpha):
    height, width = alpha.shape
    occupied_y = np.nonzero((alpha > .28).any(axis=1))[0]
    top, bottom = (occupied_y[[0, -1]] + .5) / height
    ref_top, ref_bottom = painting.rows[0], painting.rows[-1]
    levels = top + (np.array(painting.rows) - ref_top) / (ref_bottom - ref_top) * (bottom - top)
    bands = np.arange(GRID + 1)
    feature_y = np.interp(bands, [0, *LEVELS, GRID], [0, *levels, 1])
    envelope_y = np.interp(bands, [0, LEVELS[0], LEVELS[-1], GRID], [0, top, bottom, 1])
    # Track the brow, eyes and muzzle as a unit. A cat can lower its head
    # behind its front feet without the distance from its eyes to its nose
    # suddenly changing. Leave a little slack for the chest below the chin.
    eye = levels[2]
    face_y = np.interp(bands, [0, 2, 8, 12, 15, 30, GRID],
                       [0, top, eye - .092, eye, min(eye + .094, bottom - .026), bottom, 1])
    y_coords = .88 * face_y + .06 * (feature_y + envelope_y)
    # Following the tip of a turning nose row by row would shear the eyes
    # diagonally. Let the cheeks turn with the skull, then ease into the back.
    centers = np.interp(y_coords, levels, painting.centers)
    cheeks = np.exp(-((y_coords - eye) / .164) ** 4)
    centers += (painting.centers[2] - centers) * cheeks
    rows = np.zeros((GRID + 1, GRID + 1, 2), dtype=float)
    for row, y in enumerate(y_coords):
        # Soft vertical sampling suppresses isolated whiskers/fur without losing
        # the body envelope or the transparent gap under an extended paw.
        pixel = int(np.clip(y, top + .008, bottom - .008) * height)
        coverage = alpha[max(0, pixel - 3):pixel + 4].mean(axis=0)
        visible = np.flatnonzero(coverage > .13)
        center = centers[row]
        # On a pounce, the uppermost painted pixels belong to the raised tail.
        # Preserve space for the nearer ear instead of stretching it to that tail.
        left = max(.012, min(center - .22, (visible[0] - 1) / width))
        right = min(.988, max(center + .22, (visible[-1] + 2) / width))
        left_eye = center - min(painting.eye_half_width, (center - left) * .56)
        right_eye = center + min(painting.eye_half_width, (right - center) * .56)
        bounds = [0, left, left_eye, center, right_eye, right, 1]
        columns = [0, 2, 12, 16, 20, 30, GRID]
        for a, b, start, end in zip(columns, columns[1:], bounds, bounds[1:]):
            rows[row, a:b + 1, 0] = distribute(coverage, start, end, b - a + 1)
        # Across the head, move the eyes, mouth and ears together. The softer
        # contour registration outside that area still follows limbs and fur.
        head = np.exp(-((y - levels[2]) / .29) ** 4)
        rigid = np.interp(bands, [0, 4, 16, 28, GRID],
                          [0, max(.045, center - .22), center, min(.955, center + .22), 1])
        rows[row, :, 0] = rows[row, :, 0] * (1 - head) + rigid * head
        rows[row, :, 1] = y
    return rows


def main():
    grids = []
    for painting in PAINTINGS:
        with Image.open(RES / "drawable-nodpi" / painting.filename) as atlas:
            side = atlas.width // 4
            assert atlas.size == (4 * side, 4 * side)
            alpha = np.asarray(atlas.convert("RGBA"))[:, :, 3] / 255.
            for coat in range(COATS):
                y, x = divmod(coat, 4)
                cell = alpha[y * side:(y + 1) * side, x * side:(x + 1) * side]
                grids.append(texture_grid(painting, cell))

    # Monotone X within each horizontal row and monotone Y across rows prove
    # positive area for both triangles of every quad, at *any* blend fraction.
    # Reversing columns and reflecting X preserves the same property.
    encoded = np.rint(np.asarray(grids) * 65535).astype("<u2")
    xs, ys = encoded[..., 0], encoded[..., 1]
    assert np.all(xs[:, :, 1:] > xs[:, :, :-1])
    assert np.all(ys[:, 1:] > ys[:, :-1]) and np.all(ys == ys[:, :, :1])
    assert np.all(xs[:, :, 0] == 0) and np.all(xs[:, :, -1] == 65535)
    assert np.all(ys[:, 0] == 0) and np.all(ys[:, -1] == 65535)
    output = RES / "raw/cat_pose_mesh.bin"
    output.parent.mkdir(exist_ok=True)
    output.write_bytes(encoded.tobytes())


if __name__ == "__main__":
    main()
