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
    adb("wm","size","1080x2400")
    adb("wm","density","360")
    start()
    tap("Thêm sản phẩm")
    for i,s in enumerate(["Lan","12000","25000","10"]):
        tap(field=i)
        adb("input","text",s)
        time.sleep(.4)
        if "mInputShown=true" in adb("dumpsys","input_method"): adb("input","keyevent","BACK")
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
    # A TCP receiver stands in for the K80. Verify raster width, data and cut.
    import socket
    subprocess.check_call(["adb","reverse","tcp:9100","tcp:9100"])
    with socket.socket() as server:
        server.settimeout(12)
        server.bind(("127.0.0.1",9100))
        server.listen()
        tap(field=3)
        adb("input","text","127.0.0.1")
        time.sleep(.5)
        if "mInputShown=true" in adb("dumpsys","input_method"): adb("input","keyevent","BACK")
        tap("In thử")
        conn,_=server.accept()
        with conn:
            conn.settimeout(10)
            raw=conn.makefile("rb").read()
        assert raw.startswith(bytes([27,64]))
        p=2
        while raw[p:p+4]==bytes([29,118,48,0]):
            w=int.from_bytes(raw[p+4:p+6],"little")
            h=int.from_bytes(raw[p+6:p+8],"little")
            assert w==72 and 0<h<=96
            p+=8+w*h
        assert p>1000 and raw[p:]==bytes([27,100,5,29,86,1])
        print("PASS: %d bytes of ESC/POS including 576-dot image and cut" % len(raw))
    tap("Đóng")
    print("PASS: launch, create item, checkout, restart and verify persisted stock")
except Exception:
    print(adb("logcat","-b","crash","-d")[-4000:])
    raise
