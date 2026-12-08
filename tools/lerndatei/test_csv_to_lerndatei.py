"""Tests für csv_to_lerndatei.py (#201): deterministische CSV/TSV → Lerndatei Konvertierung."""

import io
import json
import pathlib
import tempfile
import unittest

try:
    from . import csv_to_lerndatei
except ImportError:
    import csv_to_lerndatei  # type: ignore[no-redef]


class CsvToLerndateiClozeTest(unittest.TestCase):
    def _convert(self, content: bytes, *, filename: str = "karten.csv", extra_args=()):
        with tempfile.TemporaryDirectory() as tmp:
            tmp_path = pathlib.Path(tmp)
            src = tmp_path / filename
            dst = tmp_path / "out.json"
            src.write_bytes(content)
            stdout = io.StringIO()
            stderr = io.StringIO()
            code = csv_to_lerndatei.main([str(src), "-o", str(dst), *extra_args], stdout=stdout, stderr=stderr)
            data = json.loads(dst.read_text(encoding="utf-8")) if dst.exists() else None
            return code, data, stdout.getvalue(), stderr.getvalue()

    def test_converts_valid_utf8_csv_cloze_cards_without_altering_text(self):
        csv_text = (
            "id,typ,text,notiz,quelle,stand,thema,schlagwoerter,anspruch,neu_einplanen,teilfragen\n"
            'phys-hzv-01,lueckentext,"Das Herzzeitvolumen beträgt {{c1::5 L/min}} bei {{c2::70/min::HF}}.",'
            '"Ruhewert beim Erwachsenen\n(Formel: HZV = SV × HF)","Silbernagl S. 190",2024-03,'
            '"Herz-Kreislauf","Kreislauf; Leitlinie; kreislauf",schwer,true,"c1:leicht;c2:mittel"\n'
            'phys-hzv-02,,"Der normale pH-Wert liegt bei {{7,35–7,45}}.",,"Silbernagl S. 192",2024-03,,,,,\n'
        )
        code, data, _out, err = self._convert(csv_text.encode("utf-8"))
        self.assertEqual(0, code, err)
        self.assertEqual("", err)
        self.assertEqual(1, data["version"])
        self.assertEqual(2, len(data["karten"]))

        first = data["karten"][0]
        self.assertEqual("phys-hzv-01", first["id"])
        self.assertEqual("lueckentext", first["typ"])
        self.assertEqual("Das Herzzeitvolumen beträgt {{c1::5 L/min}} bei {{c2::70/min::HF}}.", first["text"])
        self.assertEqual("Ruhewert beim Erwachsenen\n(Formel: HZV = SV × HF)", first["notiz"])
        self.assertEqual("Silbernagl S. 190", first["quelle"])
        self.assertEqual("2024-03", first["stand"])
        self.assertEqual("Herz-Kreislauf", first["thema"])
        self.assertEqual(["Kreislauf", "Leitlinie"], first["schlagwoerter"])
        self.assertEqual("schwer", first["anspruch"])
        self.assertTrue(first["neu_einplanen"])
        self.assertEqual(
            [
                {"schluessel": "c1", "anspruch": "leicht"},
                {"schluessel": "c2", "anspruch": "mittel"},
            ],
            first["teilfragen"],
        )

        second = data["karten"][1]
        self.assertEqual("phys-hzv-02", second["id"])
        self.assertEqual("lueckentext", second["typ"])
        self.assertEqual("Der normale pH-Wert liegt bei {{7,35–7,45}}.", second["text"])
        self.assertFalse(second.get("neu_einplanen", False))

    def test_supports_semicolon_csv_with_utf8_bom_and_tsv(self):
        semicolon_csv = (
            "id;text;quelle;stand\n"
            "k-1;Wert ist {{c1::42 mg/dl}}.;AWMF 001;2025-01\n"
        ).encode("utf-8-sig")
        code, data, _out, err = self._convert(semicolon_csv, filename="calc.csv")
        self.assertEqual(0, code, err)
        self.assertEqual("k-1", data["karten"][0]["id"])
        self.assertEqual("Wert ist {{c1::42 mg/dl}}.", data["karten"][0]["text"])

        tsv = (
            "id\ttext\tquelle\tstand\n"
            "k-2\tAorta entspringt dem {{c1::linken Ventrikel}}.\tPrometheus\t2023\n"
        ).encode("utf-8")
        code, data, _out, err = self._convert(tsv, filename="karten.tsv")
        self.assertEqual(0, code, err)
        self.assertEqual("k-2", data["karten"][0]["id"])
        self.assertEqual("Aorta entspringt dem {{c1::linken Ventrikel}}.", data["karten"][0]["text"])

    def test_warns_when_quelle_or_stand_is_missing_but_still_writes_valid_file(self):
        csv_text = "id,text,quelle,stand\nk-1,Nur {{c1::Text}},,\n"
        code, data, _out, err = self._convert(csv_text.encode("utf-8"))
        self.assertEqual(0, code)
        self.assertIsNotNone(data)
        self.assertIn("quelle", err.lower())
        self.assertIn("stand", err.lower())

    def test_rejects_missing_id_duplicate_id_and_missing_cloze(self):
        for name, csv_text in [
            ("missing_id", "id,text,quelle,stand\n,Text {{c1::x}},Q,2025\n"),
            ("duplicate_id_ci", "id,text,quelle,stand\ndup-1,A {{c1::1}},Q,2025\nDUP-1,B {{c1::2}},Q,2025\n"),
            ("no_cloze", "id,text,quelle,stand\nk-1,Ohne Lücke,Q,2025\n"),
            ("empty_cloze", "id,text,quelle,stand\nk-1,Leer {{c1::   }},Q,2025\n"),
            ("bad_anspruch", "id,text,anspruch,quelle,stand\nk-1,{{c1::a}},extrem,Q,2025\n"),
            ("bad_bool", "id,text,neu_einplanen,quelle,stand\nk-1,{{c1::a}},vielleicht,Q,2025\n"),
        ]:
            with self.subTest(name):
                code, data, _out, err = self._convert(csv_text.encode("utf-8"))
                self.assertNotEqual(0, code)
                self.assertIsNone(data)
                self.assertTrue(len(err.strip()) > 0)

    def test_rejects_oversized_fields_nul_bytes_invalid_utf8_and_too_many_cards(self):
        # Invalid UTF-8
        code, data, _out, err = self._convert(b"\xff\xfeinvalid")
        self.assertNotEqual(0, code)
        self.assertIsNone(data)
        self.assertIn("UTF-8", err)

        # NUL byte
        code, data, _out, err = self._convert(b"id,text\nk-1,{{c1::a}}\x00\n")
        self.assertNotEqual(0, code)
        self.assertIsNone(data)

        # Text > 10_000 chars
        too_long = "{{c1::" + ("a" * 10_000) + "}}"
        code, data, _out, err = self._convert(f"id,text,quelle,stand\nk-1,{too_long},Q,2025\n".encode("utf-8"))
        self.assertNotEqual(0, code)
        self.assertIsNone(data)

        # > 5000 cards
        rows = ["id,text,quelle,stand"] + [f"k-{i},{{{{c1::a}}}},Q,2025" for i in range(5001)]
        code, data, _out, err = self._convert(("\n".join(rows) + "\n").encode("utf-8"))
        self.assertNotEqual(0, code)
        self.assertIsNone(data)

    def test_update_stability_preserves_ids_and_subquestion_keys(self):
        v1 = (
            "id,text,quelle,stand\n"
            'phys-01,"{{c1::A}} und {{c2::B}}",Silbernagl,2024\n'
        ).encode("utf-8")
        v2 = (
            "id,text,quelle,stand,neu_einplanen\n"
            'phys-01,"{{c1::A (aktualisiert)}} und {{c2::B}} sowie {{c3::C}}",Silbernagl,2025,true\n'
        ).encode("utf-8")
        code1, d1, _, _ = self._convert(v1)
        code2, d2, _, _ = self._convert(v2)
        self.assertEqual(0, code1)
        self.assertEqual(0, code2)
        self.assertEqual(d1["karten"][0]["id"], d2["karten"][0]["id"])
        self.assertEqual(["c1", "c2"], [t["schluessel"] for t in d1["karten"][0]["teilfragen"]])
        self.assertEqual(["c1", "c2", "c3"], [t["schluessel"] for t in d2["karten"][0]["teilfragen"]])


class CsvToLerndateiPreparedTemplatesTest(unittest.TestCase):
    def _convert(self, csv_text: str):
        with tempfile.TemporaryDirectory() as tmp:
            tmp_path = pathlib.Path(tmp)
            src = tmp_path / "vorlage.csv"
            dst = tmp_path / "out.json"
            src.write_text(csv_text, encoding="utf-8")
            stderr = io.StringIO()
            code = csv_to_lerndatei.main([str(src), "-o", str(dst)], stdout=io.StringIO(), stderr=stderr)
            data = json.loads(dst.read_text(encoding="utf-8")) if dst.exists() else None
            return code, data, stderr.getvalue()

    def test_converts_reihenfolge_template(self):
        csv_text = (
            "id,typ,text,schritte,quelle,stand\n"
            'notfall-abcde,reihenfolge,"ABCDE-Schema in Reihenfolge","A – Atemweg | B – Beatmung | C – Kreislauf | D – Neurologie | E – Exposition","ERC 2021",2021\n'
        )
        code, data, err = self._convert(csv_text)
        self.assertEqual(0, code, err)
        card = data["karten"][0]
        self.assertEqual("notfall-abcde", card["id"])
        self.assertEqual("reihenfolge", card["typ"])
        self.assertEqual("ABCDE-Schema in Reihenfolge", card["text"])
        self.assertEqual(
            ["A – Atemweg", "B – Beatmung", "C – Kreislauf", "D – Neurologie", "E – Exposition"],
            card["schritte"],
        )

    def test_converts_tabelle_template(self):
        csv_text = (
            "id,typ,text,modus,spalten,zeilen,quelle,stand\n"
            'pharma-diuretika,tabelle,"Diuretika-Klassen",zellenweise,"Klasse | Wirkort | Kalium",'
            '"Schleifendiuretika | Henle-Schleife | ↓\nThiazide | Distaler Tubulus | ↓","Karow",2024\n'
        )
        code, data, err = self._convert(csv_text)
        self.assertEqual(0, code, err)
        card = data["karten"][0]
        self.assertEqual("tabelle", card["typ"])
        self.assertEqual("zellenweise", card["modus"])
        self.assertEqual(["Klasse", "Wirkort", "Kalium"], card["spalten"])
        self.assertEqual(
            [
                ["Schleifendiuretika", "Henle-Schleife", "↓"],
                ["Thiazide", "Distaler Tubulus", "↓"],
            ],
            card["zeilen"],
        )

    def test_converts_regelkreis_template(self):
        csv_text = (
            "id,typ,text,knoten,pfeile,stoergroesse,phase,erwartung,quelle,stand\n"
            'phys-baro,regelkreis,"Barorezeptorreflex bei Blutverlust","Blutvolumen | MAP | Sympathikus | HF",'
            '"Blutvolumen -> MAP (+) | MAP -> Sympathikus (-) | Sympathikus -> HF (+)",'
            '"Blutvolumen ↓",RR,"MAP:↓;Sympathikus:↑;HF:↑","Silbernagl",2024\n'
        )
        code, data, err = self._convert(csv_text)
        self.assertEqual(0, code, err)
        card = data["karten"][0]
        self.assertEqual("regelkreis", card["typ"])
        self.assertEqual(["Blutvolumen", "MAP", "Sympathikus", "HF"], card["knoten"])
        self.assertEqual(
            [
                {"von": "Blutvolumen", "nach": "MAP", "vorzeichen": "+"},
                {"von": "MAP", "nach": "Sympathikus", "vorzeichen": "-"},
                {"von": "Sympathikus", "nach": "HF", "vorzeichen": "+"},
            ],
            card["pfeile"],
        )
        self.assertEqual(
            [
                {
                    "stoergroesse": "Blutvolumen ↓",
                    "phase": "RR",
                    "erwartung": {"MAP": "↓", "Sympathikus": "↑", "HF": "↑"},
                }
            ],
            card["szenarien"],
        )

    def test_converts_screening_template(self):
        csv_text = (
            "id,typ,triage,leitsymptom,hinweise,diagnose,dd,unterscheidung,quelle,stand\n"
            'scr-thorax-01,screening,notfall,"Akuter Thoraxschmerz",'
            '"Vernichtungsschmerz | Ausstrahlung linker Arm | Kaltschweißigkeit",'
            '"Akutes Koronarsyndrom","Lungenembolie; Aortendissektion","EKG-ST-Hebung & Troponin",'
            '"AWMF 019-013",2024-05\n'
        )
        code, data, err = self._convert(csv_text)
        self.assertEqual(0, code, err)
        card = data["karten"][0]
        self.assertEqual("screening", card["typ"])
        self.assertEqual("notfall", card["triage"])
        self.assertEqual("Akuter Thoraxschmerz", card["leitsymptom"])
        self.assertEqual(
            ["Vernichtungsschmerz", "Ausstrahlung linker Arm", "Kaltschweißigkeit"],
            card["hinweise"],
        )
        self.assertEqual("Akutes Koronarsyndrom", card["diagnose"])
        self.assertEqual(["Lungenembolie", "Aortendissektion"], card["dd"])
        self.assertEqual("EKG-ST-Hebung & Troponin", card["unterscheidung"])

    def test_rejects_invalid_prepared_template_rows(self):
        cases = [
            ("reihenfolge_too_few_steps", "id,typ,schritte,quelle,stand\nr1,reihenfolge,Nur ein Schritt,Q,2025\n"),
            ("tabelle_mismatched_cols", "id,typ,spalten,zeilen,quelle,stand\nt1,tabelle,A | B,1 | 2 | 3,Q,2025\n"),
            ("tabelle_bad_modus", "id,typ,modus,spalten,zeilen,quelle,stand\nt1,tabelle,falsch,A | B,1 | 2,Q,2025\n"),
            (
                "regelkreis_bad_phase",
                'id,typ,knoten,pfeile,stoergroesse,phase,erwartung,quelle,stand\n'
                'rk1,regelkreis,A | B,A -> B (+),A ↓,XX,B:↓,Q,2025\n',
            ),
            (
                "regelkreis_bad_direction",
                'id,typ,knoten,pfeile,stoergroesse,phase,erwartung,quelle,stand\n'
                'rk1,regelkreis,A | B,A -> B (+),A ↓,DR,B:hoch,Q,2025\n',
            ),
            (
                "screening_bad_triage",
                'id,typ,triage,leitsymptom,hinweise,diagnose,quelle,stand\n'
                's1,screening,mittel,Husten,Fieber,Infekt,Q,2025\n',
            ),
            (
                "screening_missing_diagnose",
                'id,typ,triage,leitsymptom,hinweise,diagnose,quelle,stand\n'
                's1,screening,red_flag,Husten,Fieber,,Q,2025\n',
            ),
        ]
        for name, csv_text in cases:
            with self.subTest(name):
                code, data, err = self._convert(csv_text)
                self.assertNotEqual(0, code)
                self.assertIsNone(data)
                self.assertTrue(len(err.strip()) > 0)


if __name__ == "__main__":
    unittest.main()
