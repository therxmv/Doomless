# Smart check model

Run the scripts from this folder, in this order:

1. `make_data.py` and `extra_data.py` write the training texts. All plots are invented or come from older films.
2. `train_minilm.py <MiniLM folder> <output folder> train_v2.tsv` fine-tunes MiniLM.
3. `shrink.py <MiniLM folder> <output folder> train_v2.tsv` cuts the vocabulary and writes the 8-bit model to `model/`.
4. `check_final.py` scores that file and lists every mistake.
5. `export_app.py` copies it into the Android app with the fixtures for the unit tests.

Needs Python 3.12 with torch, transformers, tokenizers, onnxruntime and numpy.

`test_fresh.tsv`, `test_written.tsv` and `test_names.tsv` are written by hand and must not be used for training.
The results in [FINDINGS.md](../FINDINGS.md) also use `test_real.tsv`, 47 captions from a real feed. They belong to the people
who posted them, so the file isn't published. The scripts skip it when it is missing.
To use your own, write one post per line: `0` or `1` for spoiler, `marvel` or `other`, and the caption, separated by tabs.
