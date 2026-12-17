"""HONOR 720x1610, audit Demo Home, English seed data at default scale only."""
import re
import subprocess
import xml.etree.ElementTree as ET


def shell(cmd):
    return subprocess.check_output(["adb", "shell", cmd], encoding="utf8")


def check(gesture, label, popup=False):
    if gesture:
        shell(gesture + "; sleep .65")
    window = shell("dumpsys window | grep mCurrentFocus")
    assert "com.smrutra.app.audit/" in window or "Pop-up window" in window, window
    path = "/data/local/tmp/polish-" + __import__("uuid").uuid4().hex + ".xml"
    try:
        shell("uiautomator dump " + path)
        nodes = list(ET.fromstring(shell("cat " + path)).iter("node"))
    finally:
        shell("rm -f " + path)
    found = [n for n in nodes if label in (n.get("text"), n.get("content-desc"))]
    assert found, (gesture, label, [(n.get("text"), n.get("content-desc")) for n in nodes])
    if popup:
        assert not any(n.get("scrollable") == "true" for n in nodes)
        assert all(74 <= int(re.findall(r"-?\d+", n.get("bounds"))[1]) and
                   int(re.findall(r"-?\d+", n.get("bounds"))[3]) <= 1550
                   for n in nodes if n.get("text"))
    print("PASS", gesture, label, flush=True)
    return nodes


if __name__ == "__main__":
    assert "com.smrutra.app.audit/" in shell("dumpsys window | grep mCurrentFocus")
    assert "720x1610" in shell("wm size")
    assert shell("settings get system font_scale").strip() in ("1", "1.0")
    home = "Recognize meaning, 0 of 4 completed"
    menu = "Close menu"
    nodes = check("", home)
    assert not any(n.get("text") in ("Recall", "Recognize meaning", "Rate meaning", "Practice in context")
                   or re.match(r"^\d+ / \d+$", n.get("text", "")) for n in nodes)
    check("input tap 517 733", "Start", True)
    check("input swipe 350 1070 351 890 456", "Start", True)
    check("input tap 54 333", home)
    check("input swipe 585 534 515 535 460", home)
    check("input swipe 568 716 116 720 590", menu)
    check("input swipe 250 755 303 758 430", menu)
    check("input swipe 258 1120 277 590 530", menu)
    check("input swipe 210 874 601 870 437", home)
    check("input swipe 580 744 170 735 130", menu)
    check("input swipe 75 666 541 661 250", home)
    check("input tap 636 138", menu)
    check("input keyevent 4", home)
    check("input tap 636 138", menu)
    check("input tap 71 435", home)
    check("input tap 636 138", menu)
    check("input tap 634 155", home)
    check("input tap 355 128", "Hindi")
    check("input swipe 524 386 151 385 348", "Hindi")
    check("input keyevent 4", home)
    check("input swipe 543 1087 422 651 594", "Menu")
