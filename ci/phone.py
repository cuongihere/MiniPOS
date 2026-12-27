#!/usr/bin/env python3
import subprocess, time, re, xml.etree.ElementTree as ET
pkg="vn.cuongihere.minipos"
def adb(*args):
    return subprocess.check_output(["adb","shell",*map(str,args)],timeout=25).decode().strip()
def screen():
    adb("uiautomator","dump","/sdcard/window.xml")
    return list(ET.fromstring(adb("cat","/sdcard/window.xml")).iter("node"))
def tap(label=None,field=None):
    for _ in range(5):
        nodes=screen()
        found=[n for n in nodes if (n.get("class")=="android.widget.EditText" if field!=None else label in [n.get("text"),n.get("content-desc")])]
        i=field or 0
        if len(found)>i:
            x,y,u,v=map(int,re.findall(r"\d+",found[i].get("bounds")))
            adb("input","tap",(x+u)//2,(y+v)//2)
            time.sleep(.5)
            return
        time.sleep(1)
    raise AssertionError((label,field,[n.get("text") for n in nodes]))
def start():
    print(adb("am","start","-W","-n",pkg+"/vn.minipos.MainActivity"))
    time.sleep(4)
try:
    adb("wm","size","1080x2280")
    adb("wm","density","360")
    start()
    tap("Thêm sản phẩm")
    for i,s in enumerate(["Lan","12000","25000","10"]):
        tap(field=i)
        adb("input","text",s)
        time.sleep(.4)
        adb("input","keyevent","BACK")
    tap("Lưu")
    tap("Thêm")
    value=next(n.get("text") for n in screen() if n.get("text","").startswith("Xem đơn"))
    tap(value)
    tap("Chỉ lưu đơn")
    tap("Đóng")
    adb("am","force-stop",pkg)
    start()
    assert any(n.get("text")=="Tồn 9" for n in screen())
    tap("Hóa đơn")
    tap("Cài đặt")
    tap("Đóng")
    print("PASS: launch, create item, checkout, restart and verify persisted stock")
except Exception:
    print(adb("logcat","-b","crash","-d")[-4000:])
    raise
