"""Integration checks on an isolated loopback server and a disposable copy of the data."""
import http.cookiejar
import os
from pathlib import Path
import shutil
import socket
import subprocess
import tempfile
import time
import unittest
from urllib.error import HTTPError, URLError
from urllib.request import build_opener, HTTPCookieProcessor, Request

ROOT = Path(__file__).resolve().parents[1]


class PortalTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        tmp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(tmp.cleanup)
        cls.path = Path(tmp.name)
        shutil.copytree(ROOT / "data", cls.path / "data", ignore=shutil.ignore_patterns("items"))
        with socket.socket() as s:
            s.bind(("127.0.0.1", 0))
            port = s.getsockname()[1]
        cls.url = f"http://127.0.0.1:{port}"
        cls.http = build_opener(HTTPCookieProcessor(http.cookiejar.CookieJar()))
        child = subprocess.Popen([os.environ.get("JAVA_EXE","java"), "-jar",str(ROOT/"app/campus-hub.jar")],
            env={**os.environ,"PORT":str(port),"LOST_FOUND_DATA":str(cls.path/"items")},
            cwd=cls.path,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
        def stop():
            child.terminate()
            child.wait(timeout=10)
        cls.addClassCleanup(stop)
        for _ in range(70):
            try:
                if cls.http.open(cls.url+"/", timeout=2).status == 200: return
            except (OSError,URLError): time.sleep(.1)
        raise RuntimeError("Unileeds mini did not start. Set JAVA_EXE to Java 17+.")

    def get(self,path,data=None):
        try: response=self.http.open(Request(self.url+path,data=data),timeout=4)
        except HTTPError as exc: response=exc
        with response: return response.status,response.read().decode()

    def test_shared_navigation(self):
        for url in ["/","/timetable","/exam","/notifications","/notifications/history","/lost-found","/lost-found/new","/planner"]:
            with self.subTest(url=url):
                status,html=self.get(url)
                self.assertEqual(status,200)
                self.assertIn('aria-label="Campus navigation"',html)
                self.assertEqual(html.count('aria-current="page"'),1)
                self.assertIn('/hub/campus.css',html)

    def test_live_search_asset_and_fragment(self):
        status,script=self.get("/lost-found/assets/main.js")
        self.assertEqual(status,200)
        self.assertIn("addEventListener('input'",script)
        status,fragment=self.get("/lost-found/results?q=red")
        self.assertEqual(status,200)
        self.assertIn("Search results",fragment)
        self.assertNotIn("<html",fragment)

    def test_timetable_dates_and_exam_search(self):
        status,html=self.get("/timetable?date=2026-12-02")
        self.assertEqual(status,200)
        self.assertLess(html.index("09:00"),html.index("11:00"))
        self.assertIn("Roger Stevens Building",html)
        self.assertIn("No classes scheduled",self.get("/timetable?date=2026-12-06")[1])
        self.assertEqual(self.get("/timetable?date=2026-02-30")[0],400)
        self.assertIn("A-14",self.get("/exam?q=comp2850")[1])
        self.assertIn("No exams match",self.get("/exam?q=missing000")[1])

    def test_source_driven_overview(self):
        csv=self.path/"data/timetable.csv"; original=csv.read_bytes()
        try:
            header="date,moduleCode,moduleName,type,startTime,endTime,room\n"
            csv.write_text(header+"2001-01-01,OLD,Old class,Lab,10:00,11:00,A\n",encoding="utf-8")
            self.assertIn("No upcoming classes",self.get("/")[1])
            csv.write_text(header+"2099-09-10,TEST,Future theory,Lab,13:00,14:00,B\n",encoding="utf-8")
            self.assertIn("Future theory",self.get("/")[1])
            csv.write_text("Invalid header",encoding="utf-8")
            self.assertIn("Timetable unavailable",self.get("/")[1])
        finally: csv.write_bytes(original)

    def test_notification_history_and_restore(self):
        path="/notifications/notices/festive-pop-up"
        self.assertIn("Festive LUU Pop-Up",self.get(path)[1])
        self.assertIn("Festive LUU Pop-Up",self.get(path+"/dismiss",b"")[1])
        self.assertNotIn("Festive LUU Pop-Up",self.get("/notifications?category=events")[1])
        self.assertIn("Festive LUU Pop-Up",self.get(path+"/restore",b"")[1])
        self.assertNotIn("Festive LUU Pop-Up",self.get("/notifications/history")[1])
        self.assertEqual(self.get("/notifications?category=unknown")[0],400)

if __name__=="__main__":
    unittest.main(verbosity=2)
