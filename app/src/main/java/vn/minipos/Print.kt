package vn.minipos

import android.content.*
import android.graphics.*
import android.text.*
import androidx.core.content.FileProvider
import java.io.*
import java.net.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

fun Long.stamp()=Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
fun receipt(c:Config,b:Bill?):Bitmap {
    val blocks=mutableListOf<StaticLayout>()
    fun row(s:String, size:Int=26,bold:Boolean=false,align:Layout.Alignment=Layout.Alignment.ALIGN_NORMAL) {
        if(s.isBlank())return
        val p=TextPaint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.BLACK;textSize=size.toFloat();isFakeBoldText=bold}
        blocks+=StaticLayout.Builder.obtain(s,0,s.length,p,c.width-24).setAlignment(align).build()
    }
    val mid=Layout.Alignment.ALIGN_CENTER
    val end=Layout.Alignment.ALIGN_OPPOSITE
    row(c.shop,36,true,mid)
    row(c.info,24,false,mid)
    row(if(b==null)"IN THỬ • Tiếng Việt 123.456 đ" else "PHIẾU BÁN HÀNG #"+b.id,28,true,mid)
    row((b?.time?:System.currentTimeMillis()).stamp(),23,false,mid)
    if(b!=null){
        row(b.buyer)
        for(l in b.lines){
            row(l.item.name,26,true)
            row("${l.qty} × ${l.item.price.money()}    ${l.amount.money()}",24,false,end)
        }
        row("Tiền hàng   "+b.goods.money(),26,false,end)
        if(b.discount>0)row("Giảm   −"+b.discount.money(),26,false,end)
        if(b.ship>0)row("Phí giao   "+b.ship.money(),26,false,end)
        row("TỔNG   "+b.total.money(),34,true,end)
        row(b.note)
    }
    row(c.footer,24,false,mid)
    val h=blocks.sumOf{it.height+5}+30
    require(h<24000){"Bill quá dài"}
    val bmp=Bitmap.createBitmap(c.width,h,Bitmap.Config.RGB_565)
    val canvas=Canvas(bmp)
    canvas.drawColor(Color.WHITE)
    canvas.translate(12f,12f)
    blocks.forEach{it.draw(canvas);canvas.translate(0f,it.height+5f)}
    return bmp
}
fun share(context:Context,b:Bill,image:Bitmap){
    val file=File(File(context.cacheDir,"receipts").apply{mkdirs()},"MiniPOS-${b.id}.png")
    file.outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
    val uri=FileProvider.getUriForFile(context,context.packageName+".files",file)
    val intent=Intent(Intent.ACTION_SEND).apply {
        type="image/png"
        putExtra(Intent.EXTRA_STREAM,uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent,"Gửi hóa đơn"))
}
private val timer=Executors.newSingleThreadScheduledExecutor()
fun printBill(c:Config,b:Bill?):String {
    require(validIp(c.ip)){"Nhập IP máy in trong Cài đặt"}
    val image=receipt(c,b)
    val address=InetSocketAddress(c.ip,c.port)
    // Reconnect only before sending the first byte. A write error is ambiguous.
    for(attempt in 1..2){
        Socket().use { s ->
            try { s.connect(address,3000) }
            catch(e:IOException){
                if(attempt==2)error("Không kết nối được máy in. Kiểm tra IP và Wi-Fi")
                Thread.sleep(400)
                return@use
            }
            val timeout=timer.schedule(Runnable{runCatching{s.close()}},25,TimeUnit.SECONDS)
            try {
                val out=s.getOutputStream()
                out.write(byteArrayOf(27,64))
                val w=image.width/8
                val pixels=IntArray(image.width)
                for(top in 0 until image.height step 96){
                    val h=minOf(96,image.height-top)
                    val packet=ByteArray(8+w*h)
                    byteArrayOf(29,118,48,0,w.toByte(),0,h.toByte(),0).copyInto(packet)
                    repeat(h){ y ->
                        image.getPixels(pixels,0,image.width,0,top+y,image.width,1)
                        pixels.forEachIndexed { x,p ->
                            if(Color.red(p)<150){
                                val i=8+y*w+x/8
                                packet[i]=(packet[i].toInt() or (128 shr (x%8))).toByte()
                            }
                        }
                    }
                    out.write(packet)
                }
                out.write(byteArrayOf(27,100,5))
                if(c.cut)out.write(byteArrayOf(29,86,1))
                out.flush()
                return "Đã gửi tới máy in. Kiểm tra giấy trước khi in lại"
            } catch(e:IOException){error("Gửi gián đoạn. Kiểm tra bill trước khi in lại")}
            finally {timeout.cancel(false)}
        }
    }
    error("Máy in không phản hồi")
}
