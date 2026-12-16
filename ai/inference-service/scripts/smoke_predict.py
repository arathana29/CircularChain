"""POST one image to /v1/predict using only the standard library.

Useful inside the inference container, where no external HTTP client exists:

    python scripts/smoke_predict.py --url http://127.0.0.1:8090 \
        --image /tmp/sample.jpg

It prints the JSON response and exits 1 on a non-200 answer.
"""

from __future__ import annotations

import argparse
import json
import mimetypes
import urllib.request
import uuid
from pathlib import Path


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--url", default="http://127.0.0.1:8090")
    parser.add_argument("--image", required=True, type=Path)
    args = parser.parse_args()

    boundary = "cc" + uuid.uuid4().hex
    content_type = mimetypes.guess_type(args.image.name)[0] or "image/jpeg"
    body = (
        f"--{boundary}\r\n"
        f'Content-Disposition: form-data; name="file"; filename="{args.image.name}"\r\n'
        f"Content-Type: {content_type}\r\n\r\n"
    ).encode() + args.image.read_bytes() + f"\r\n--{boundary}--\r\n".encode()

    request = urllib.request.Request(
        args.url.rstrip("/") + "/v1/predict", data=body,
        headers={"Content-Type": f"multipart/form-data; boundary={boundary}"},
        method="POST")
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            print(json.dumps(json.loads(response.read()), indent=2))
            return 0
    except urllib.error.HTTPError as error:
        print(error.read().decode("utf-8", "replace"))
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
