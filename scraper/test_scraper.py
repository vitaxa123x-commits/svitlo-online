import unittest
from update_schedule import PoltavaOblenergoAdapter


class TestPoltavaAdapter(unittest.TestCase):
    def setUp(self):
        self.adapter = PoltavaOblenergoAdapter()

    def test_parse_gpv_html_24_hours(self):
        cells = "".join(
            f'<td class="{"light_2" if i in (2, 3, 14, 15) else "light_1"}"></td>'
            for i in range(24)
        )
        html = f"<table><tr><th>1.1</th>{cells}</tr></table>"
        parsed = self.adapter._parse_gpv_html(html)
        self.assertIn("1.1", parsed)
        intervals = parsed["1.1"]
        self.assertEqual(intervals[0], {"start": "00:00", "end": "02:00", "state": "on"})
        self.assertEqual(intervals[1], {"start": "02:00", "end": "04:00", "state": "off"})
        self.assertEqual(intervals[2], {"start": "04:00", "end": "14:00", "state": "on"})
        self.assertEqual(intervals[3], {"start": "14:00", "end": "16:00", "state": "off"})
        self.assertEqual(intervals[4], {"start": "16:00", "end": "24:00", "state": "on"})

    def test_detect_emergency_gav(self):
        res = self.adapter._detect_emergency("<div>Увага! Застосовано ГАВ по області.</div>")
        self.assertTrue(res["active"])
        self.assertEqual(res["type"], "GAV")

    def test_detect_emergency_none(self):
        res = self.adapter._detect_emergency("<div>Графік погодинних відключень на сьогодні.</div>")
        self.assertFalse(res["active"])
        self.assertEqual(res["type"], "NONE")


if __name__ == "__main__":
    unittest.main()
