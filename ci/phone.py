#!/usr/bin/env python3
import subprocess, time, re, xml.etree.ElementTree as ET
pkg="vn.cuongihere.minipos.k80"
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
    adb("wm","size","1080x2900")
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
    tap(field=0)
    adb("input","keyevent","KEYCODE_MOVE_END")
    adb("input","keyevent",*(["KEYCODE_DEL"]*5))
    adb("input","text","23500")
    if "mInputShown=true" in adb("dumpsys","input_method"): adb("input","keyevent","BACK")
    adb("input","swipe",540,1960,540,980,400)
    tap("Chỉ lưu đơn")
    assert any("23.500" in n.get("text","") for n in screen())
    tap("Đóng")
    adb("am","force-stop",pkg)
    start()
    assert any(n.get("text")=="Tồn 9" for n in screen())
    assert any("25.000" in n.get("text","") for n in screen())
    tap("Hóa đơn")
    tap("Cài đặt")
    # A TCP receiver stands in for the K80. Verify raster width, data and cut.
    import socket
    subprocess.check_call(["adb","reverse","tcp:9100","tcp:9100"])
    with socket.socket() as server:
        server.settimeout(12)
        server.bind(("127.0.0.1",9100))
        server.listen()
        tap("Tìm máy in Wi-Fi")
        tap("Quay lại")
        tap(field=0)
        adb("input","text","127.0.0.1")
        time.sleep(.5)
        if "mInputShown=true" in adb("dumpsys","input_method"): adb("input","keyevent","BACK")
        time.sleep(.8)
        tap("Kiểm tra kết nối")
        conn,_=server.accept()
        with conn:
            conn.settimeout(6)
            assert conn.recv(1)==b""
        assert any("Đã kết nối" in n.get("text","") for n in screen())
        print("PASS: discovery dialog and connection test without printing")
        for mode in ["ESC *","Raster","Chữ","TSPL"]:
            if mode!="ESC *": tap(mode)
            tap("In thử")
            conn,_=server.accept()
            with conn:
                conn.settimeout(10)
                raw=conn.makefile("rb").read()
            if mode=="TSPL":
                assert raw.startswith(b"SIZE 72 mm,")
                assert b"GAP 0 mm,0 mm\r\n" in raw
                m=re.search(rb"CLS\r\nBITMAP 0,8,72,(\d+),0,",raw)
                assert m
                raster=raw[m.end():m.end()+72*int(m[1])]
                assert raster[:72]==b"\xff"*72 and len(set(raster))>1
                assert raw[m.end()+len(raster):]==b"\r\nPRINT 1,1\r\n"
                print("PASS: TSPL continuous roll",len(raw))
                continue
            assert raw.startswith(bytes([27,64]))
            assert raw.endswith(bytes([10]*5+[29,86,1]))
            if mode=="ESC *":
                assert raw[2:5]==bytes([27,51,24])
                p=5
                while raw[p:p+3]==bytes([27,42,33]):
                    assert int.from_bytes(raw[p+3:p+5],"little")==576
                    p+=6+576*3
                    assert raw[p-1]==10
                assert p>1000 and raw[p:-8]==bytes([27,50])
            elif mode=="Raster":
                p=2
                while raw[p:p+4]==bytes([29,118,48,0]):
                    w=int.from_bytes(raw[p+4:p+6],"little")
                    h=int.from_bytes(raw[p+6:p+8],"little")
                    assert w==72 and 0<h<=24
                    p+=8+w*h
                assert p>1000 and p==len(raw)-8
            else:
                assert b"MINIPOS TEST K80" in raw
            print("PASS",mode,len(raw))
            time.sleep(1.5)
    adb("input","keyevent","BACK")
    print("PASS: launch, create item, checkout, restart and verify persisted stock")
except Exception:
    print(adb("logcat","-b","crash","-d")[-4000:])
    raise
