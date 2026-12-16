"""Image validation shared by the endpoint and tests.

The real format is decided by magic bytes and a full Pillow decode. The
declared Content-Type is never trusted on its own.
"""

from __future__ import annotations

import io
import uuid

from PIL import Image, UnidentifiedImageError

MAX_SUPPORTED_FORMATS = {"JPEG", "PNG"}


class InvalidImage(ValueError):
    pass


def detect_magic(data: bytes) -> str | None:
    if len(data) >= 3 and data[0:3] == b"\xff\xd8\xff":
        return "JPEG"
    if len(data) >= 8 and data[0:8] == b"\x89PNG\r\n\x1a\n":
        return "PNG"
    return None


def load_image(data: bytes, max_bytes: int, max_pixels: int) -> Image.Image:
    if not data:
        raise InvalidImage("The image is empty.")
    if len(data) > max_bytes:
        raise InvalidImage("The image is larger than the allowed size.")
    magic = detect_magic(data)
    if magic not in MAX_SUPPORTED_FORMATS:
        raise InvalidImage("Only JPEG or PNG images are accepted.")
    try:
        with Image.open(io.BytesIO(data)) as probe:
            probe.verify()
        image = Image.open(io.BytesIO(data))
        image.load()
    except (UnidentifiedImageError, OSError, ValueError) as exc:
        raise InvalidImage("The file is not a valid image.") from exc
    if image.format not in MAX_SUPPORTED_FORMATS:
        raise InvalidImage("Only JPEG or PNG images are accepted.")
    width, height = image.size
    if width <= 0 or height <= 0:
        raise InvalidImage("The image has no usable size.")
    if width * height > max_pixels:
        raise InvalidImage("The image has too many pixels.")
    return image.convert("RGB")


def new_inference_id() -> str:
    return uuid.uuid4().hex
