"""Generate a self-contained PDF reader capability probe, not an LLM.
Requires Python 3 and pypdf. No network calls or external actions.
"""
import argparse
from pypdf import PdfWriter
from pypdf.generic import DecodedStreamObject, NameObject, DictionaryObject

def build(path):
    writer = PdfWriter()
    page = writer.add_blank_page(width=595, height=842)
    font = DictionaryObject({
        NameObject("/Type"): NameObject("/Font"),
        NameObject("/Subtype"): NameObject("/Type1"),
        NameObject("/BaseFont"): NameObject("/Helvetica"),
    })
    page[NameObject("/Resources")] = DictionaryObject({
        NameObject("/Font"): DictionaryObject({NameObject("/F1"): font})
    })
    stream = DecodedStreamObject()
    stream.set_data(b"BT /F1 20 Tf 50 770 Td (ECOAI Portable - PDF capability probe) Tj /F1 12 Tf 0 -32 Td (This document tests local PDF JavaScript support.) Tj 0 -22 Td (If supported, a dialog will display a local calculation.) Tj 0 -22 Td (No AI model is embedded in this diagnostic.) Tj ET")
    page[NameObject("/Contents")] = writer._add_object(stream)
    writer.add_js("app.alert('ECOAI local JavaScript test: 6 x 7 = ' + (6 * 7));")
    with open(path, "wb") as output:
        writer.write(output)

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output")
    build(parser.parse_args().output)
