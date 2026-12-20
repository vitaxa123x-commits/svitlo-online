"""
Модульний скрапер графіків відключень світла для GitHub Actions → data/schedule.json.
Підтримує додавання нових областей через окремі адаптери (RegionAdapter).
"""

from __future__ import annotations

import json
import os
import re
import sys
from abc import ABC, abstractmethod
from datetime import datetime, timezone, timedelta
from pathlib import Path
from typing import Any

import requests
from bs4 import BeautifulSoup

KYIV_TZ = timezone(timedelta(hours=2))
DATA_PATH = Path(__file__).resolve().parent.parent / "data" / "schedule.json"


class RegionAdapter(ABC):
    """Базовий клас адаптера для обленерго."""

    region_id: str
    region_name: str

    @abstractmethod
    def fetch_schedule(self, existing_data: dict[str, Any]) -> dict[str, Any]:
        """Отримує та нормалізує графік у єдиний формат schedule.json."""


class PoltavaOblenergoAdapter(RegionAdapter):
    """Адаптер для АТ «Полтаваобленерго» (poe.pl.ua)."""

    region_id = "poltava"
    region_name = "Полтаваобленерго"

    GPV_INFO_URL = "https://www.poe.pl.ua/customs/newgpv-info.php"
    POWER_OUTAGES_URL = "https://www.poe.pl.ua/disconnection/power-outages/"
    HEADERS = {
        "User-Agent": (
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        ),
        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        "Accept-Language": "uk-UA,uk;q=0.9,en;q=0.8",
        "Referer": "https://www.poe.pl.ua/disconnection/power-outages/",
    }

    ALL_QUEUES = [
        "1.1", "1.2",
        "2.1", "2.2",
        "3.1", "3.2",
        "4.1", "4.2",
        "5.1", "5.2",
        "6.1", "6.2",
    ]

    def fetch_schedule(self, existing_data: dict[str, Any]) -> dict[str, Any]:
        now = datetime.now(KYIV_TZ)
        today_str = now.strftime("%d-%m-%Y")
        iso_date = now.strftime("%Y-%m-%d")

        session = requests.Session()
        session.headers.update(self.HEADERS)

        emergency_mode = {
            "active": False,
            "type": "NONE",
            "message": "",
        }
        queues: dict[str, list[dict[str, str]]] = {}

        # 1. Спроба отримати сторінку ГПВ (для перевірки ГАВ/СГАВ та текстових оголошень)
        page_html = ""
        try:
            resp_page = session.get(self.POWER_OUTAGES_URL, timeout=20)
            if resp_page.status_code == 200:
                page_html = resp_page.text
                emergency_mode = self._detect_emergency(page_html)
        except requests.RequestException:
            pass

        # 2. Спроба отримати таблицю ГПВ через customs/newgpv-info.php
        gpv_html = ""
        fetch_error = None
        try:
            payload = {"seldate": json.dumps({"date_in": today_str})}
            resp_api = session.post(self.GPV_INFO_URL, data=payload, timeout=20)
            if resp_api.status_code == 200 and len(resp_api.text.strip()) > 30:
                gpv_html = resp_api.text
            else:
                fetch_error = f"HTTP {resp_api.status_code} від newgpv-info.php"
        except requests.RequestException as exc:
            fetch_error = str(exc)

        if gpv_html:
            queues = self._parse_gpv_html(gpv_html)

        if not queues and page_html:
            queues = self._parse_gpv_html(page_html)

        # Якщо не вдалося розпарсити — зберігаємо останній робочий графік і позначаємо помилку
        if not queues:
            preserved_queues = existing_data.get("queues") or self._empty_queues()
            return {
                "schemaVersion": 1,
                "region": self.region_id,
                "regionName": self.region_name,
                "date": iso_date,
                "updatedAt": now.isoformat(),
                "sourceStatus": "error",
                "lastError": fetch_error or "Не вдалося розпарсити графік з poe.pl.ua",
                "emergencyMode": emergency_mode,
                "queues": preserved_queues,
                "cities": existing_data.get("cities", self._default_cities()),
            }

        return {
            "schemaVersion": 1,
            "region": self.region_id,
            "regionName": self.region_name,
            "date": iso_date,
            "updatedAt": now.isoformat(),
            "sourceStatus": "ok",
            "lastError": "",
            "emergencyMode": emergency_mode,
            "queues": queues,
            "cities": existing_data.get("cities", self._default_cities()),
        }

    def _detect_emergency(self, html: str) -> dict[str, Any]:
        text = BeautifulSoup(html, "lxml").get_text(" ", strip=True)
        lowered = text.lower()
        if "сгав" in lowered or "спеціальний графік аварійних" in lowered:
            return {
                "active": True,
                "type": "SGAV",
                "message": "Застосовано спеціальні графіки аварійних відключень (СГАВ).",
            }
        if "гав" in lowered or "графік аварійних відключень" in lowered or "аварійні відключення" in lowered:
            return {
                "active": True,
                "type": "GAV",
                "message": "Діють графіки аварійних відключень (ГАВ). Можливі відхилення від ГПВ.",
            }
        return {"active": False, "type": "NONE", "message": ""}

    def _parse_gpv_html(self, html: str) -> dict[str, list[dict[str, str]]]:
        """Парсить HTML таблицю ГПВ Полтаваобленерго у список інтервалів по чергах."""
        soup = BeautifulSoup(html, "lxml")
        tables = soup.find_all("table")
        parsed: dict[str, list[dict[str, str]]] = {}

        for table in tables:
            rows = table.find_all("tr")
            if len(rows) < 2:
                continue

            for row in rows:
                cells = row.find_all(["th", "td"])
                if len(cells) < 25:
                    continue
                label_text = cells[0].get_text(" ", strip=True)
                queue_match = re.search(r"([1-6](?:[.,][12])?)", label_text)
                if not queue_match:
                    continue

                queue_key = queue_match.group(1).replace(",", ".")
                target_keys = (
                    [f"{queue_key}.1", f"{queue_key}.2"]
                    if "." not in queue_key
                    else [queue_key]
                )

                intervals: list[dict[str, str]] = []
                # Очікуємо 24 або 48 клітинок (по 1 годині або по 30 хв)
                slot_cells = cells[1:]
                if len(slot_cells) >= 48:
                    slot_minutes = 30
                    slot_cells = slot_cells[:48]
                else:
                    slot_minutes = 60
                    slot_cells = slot_cells[:24]

                for idx, cell in enumerate(slot_cells):
                    state = self._classify_cell(cell)
                    start_min = idx * slot_minutes
                    end_min = (idx + 1) * slot_minutes
                    intervals.append(
                        {
                            "start": f"{start_min // 60:02d}:{start_min % 60:02d}",
                            "end": f"{end_min // 60:02d}:{end_min % 60:02d}",
                            "state": state,
                        }
                    )

                merged = self._merge_intervals(intervals)
                for k in target_keys:
                    parsed[k] = merged

        return parsed

    @staticmethod
    def _classify_cell(cell: Any) -> str:
        classes = " ".join(cell.get("class", [])).lower()
        style = (cell.get("style") or "").lower()
        text = cell.get_text(strip=True).lower()

        if "light_2" in classes or "off" in classes or "red" in classes or "#ff" in style or text in {"-", "в", "off"}:
            return "off"
        if "light_3" in classes or "maybe" in classes or "yellow" in classes or "possible" in classes or text in {"?", "м"}:
            return "possible"
        return "on"

    @staticmethod
    def _merge_intervals(slots: list[dict[str, str]]) -> list[dict[str, str]]:
        if not slots:
            return []
        merged: list[dict[str, str]] = [dict(slots[0])]
        for slot in slots[1:]:
            if slot["state"] == merged[-1]["state"]:
                merged[-1]["end"] = slot["end"]
            else:
                merged.append(dict(slot))
        return merged

    def _empty_queues(self) -> dict[str, list[dict[str, str]]]:
        return {
            q: [{"start": "00:00", "end": "24:00", "state": "on"}]
            for q in self.ALL_QUEUES
        }

    @staticmethod
    def _default_cities() -> list[dict[str, Any]]:
        return [
            {
                "name": "Полтава",
                "streets": [
                    {"name": "вул. Соборності", "houses": [{"number": "1", "queue": "1.1"}, {"number": "15", "queue": "1.2"}, {"number": "46", "queue": "2.1"}]},
                    {"name": "вул. Європейська", "houses": [{"number": "2", "queue": "2.2"}, {"number": "66", "queue": "3.1"}, {"number": "108", "queue": "3.2"}]},
                    {"name": "вул. Небесної Сотні", "houses": [{"number": "17", "queue": "4.1"}, {"number": "74", "queue": "4.2"}]},
                    {"name": "просп. Віталія Грицаєнка", "houses": [{"number": "10", "queue": "5.1"}, {"number": "22", "queue": "5.2"}]},
                    {"name": "вул. Івана Мазепи", "houses": [{"number": "26", "queue": "6.1"}, {"number": "45", "queue": "6.2"}]},
                ],
            },
            {
                "name": "Кременчук",
                "streets": [
                    {"name": "просп. Свободи", "houses": [{"number": "12", "queue": "1.1"}, {"number": "55", "queue": "2.2"}]},
                    {"name": "вул. Соборна", "houses": [{"number": "8", "queue": "3.1"}, {"number": "29", "queue": "4.1"}]},
                    {"name": "вул. Небесної Сотні", "houses": [{"number": "5", "queue": "5.2"}, {"number": "21", "queue": "6.1"}]},
                ],
            },
            {
                "name": "Лубни",
                "streets": [
                    {"name": "просп. Володимирський", "houses": [{"number": "10", "queue": "1.2"}, {"number": "42", "queue": "3.2"}]},
                    {"name": "вул. Ярослава Мудрого", "houses": [{"number": "14", "queue": "5.1"}]},
                ],
            },
            {
                "name": "Миргород",
                "streets": [
                    {"name": "вул. Гоголя", "houses": [{"number": "33", "queue": "2.1"}, {"number": "112", "queue": "4.2"}]},
                ],
            },
            {
                "name": "Горішні Плавні",
                "streets": [
                    {"name": "просп. Героїв Дніпра", "houses": [{"number": "18", "queue": "6.2"}, {"number": "54", "queue": "1.1"}]},
                ],
            },
        ]


ADAPTERS: dict[str, RegionAdapter] = {
    "poltava": PoltavaOblenergoAdapter(),
}


def main() -> int:
    region = os.environ.get("SVITLO_REGION", "poltava").strip().lower()
    adapter = ADAPTERS.get(region)
    if adapter is None:
        print(f"Unknown region adapter: {region}", file=sys.stderr)
        return 1

    existing_data: dict[str, Any] = {}
    if DATA_PATH.exists():
        try:
            existing_data = json.loads(DATA_PATH.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError):
            existing_data = {}

    updated = adapter.fetch_schedule(existing_data)
    DATA_PATH.parent.mkdir(parents=True, exist_ok=True)
    DATA_PATH.write_text(
        json.dumps(updated, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    print(f"Updated {DATA_PATH} for region={region}, status={updated['sourceStatus']}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
