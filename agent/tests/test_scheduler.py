import xml.etree.ElementTree as ET
from pathlib import Path

from usage_widget.scheduler import TASK_NAME, register_task, task_xml

NS = {"t": "http://schemas.microsoft.com/windows/2004/02/mit/task"}
CMD = r"C:\tools\usage widget\Scripts\usage-widget-bg.exe"


def parsed():
    return ET.fromstring(task_xml(CMD, user=r"LAPTOP\owner").split("?>", 1)[1])


def test_runs_at_normal_priority():
    # Windows' own default, 7, leaves a run starved on a busy laptop until its time limit stops it.
    assert parsed().find("t:Settings/t:Priority", NS).text == "5"


def test_triggers():
    root = parsed()
    rep = root.find("t:Triggers/t:TimeTrigger/t:Repetition/t:Interval", NS)
    assert rep.text == "PT10M"
    logon = root.find("t:Triggers/t:LogonTrigger", NS)
    assert logon.find("t:UserId", NS).text == r"LAPTOP\owner"
    sub = root.find("t:Triggers/t:EventTrigger/t:Subscription", NS).text
    assert 'Path="System"' in sub
    assert "Microsoft-Windows-Power-Troubleshooter" in sub
    assert "EventID=1" in sub


def test_settings_and_principal():
    root = parsed()
    assert root.find("t:Settings/t:RunOnlyIfNetworkAvailable", NS).text == "true"
    assert root.find("t:Settings/t:Hidden", NS).text == "true"
    assert root.find("t:Settings/t:DisallowStartIfOnBatteries", NS).text == "false"
    assert root.find("t:Settings/t:MultipleInstancesPolicy", NS).text == "IgnoreNew"
    assert root.find("t:Principals/t:Principal/t:RunLevel", NS).text == "LeastPrivilege"
    assert root.find("t:Principals/t:Principal/t:LogonType", NS).text == "InteractiveToken"


def test_runs_the_background_script():
    assert parsed().find("t:Actions/t:Exec/t:Command", NS).text == CMD


def test_register_runs_schtasks_with_a_utf16_file():
    seen = {}

    def runner(cmd, **kw):
        seen["cmd"] = cmd
        path = Path(cmd[cmd.index("/XML") + 1])
        seen["text"] = path.read_bytes().decode("utf-16")

        class R:
            returncode = 0
            stdout = stderr = ""
        return R()

    register_task(task_xml(CMD, user="owner"), runner=runner)
    cmd = seen["cmd"]
    assert cmd[:4] == ["schtasks", "/Create", "/TN", TASK_NAME]
    assert TASK_NAME == "usage-widget push"
    assert cmd[-1] == "/F"
    assert "PT10M" in seen["text"]
    assert not Path(cmd[cmd.index("/XML") + 1]).exists()  # temp file removed
