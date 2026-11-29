"""MkDocs hook: links the user guide's own stylesheets with a hash of their
contents, such as extra.css?h=1a2b3c4d, so a browser fetches a changed
stylesheet at once instead of using the copy it has cached."""

import hashlib
import os
import re

_hashes = {}


def on_config(config):
    _hashes.clear()
    for path in config["extra_css"]:
        path = str(path)
        with open(os.path.join(config["docs_dir"], path), "rb") as f:
            _hashes[path] = hashlib.sha256(f.read()).hexdigest()[:8]
    return config


def on_post_page(output, page, config):
    for path, digest in _hashes.items():
        # The link is relative to the page, such as ../stylesheets/extra.css
        output = re.sub(r'(href="[^"]*' + re.escape(path) + r')"',
                        r'\1?h=' + digest + '"', output)
    return output
