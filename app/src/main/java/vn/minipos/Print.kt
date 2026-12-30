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
private fun sendStripes(out:OutputStream,image:Bitmap){
    val width=image.width
    out.write(byteArrayOf(27,51,24))
    val line=IntArray(width)
    for(top in 0 until image.height step 24){
        val stripe=ByteArray(6+width*3)
        byteArrayOf(27,42,33,width.toByte(),(width shr 8).toByte()).copyInto(stripe)
        repeat(minOf(24,image.height-top)){y->
            image.getPixels(line,0,width,0,top+y,width,1)
            line.forEachIndexed{x,p->
                if(Color.red(p)<150){
                    val i=5+x*3+y/8
                    stripe[i]=(stripe[i].toInt() or (128 shr (y%8))).toByte()
                }
            }
        }
        stripe[stripe.lastIndex]=10
        out.write(stripe)
        out.flush()
        Thread.sleep(35)
    }
    out.write(byteArrayOf(27,50))
}
private fun plain(c:Config,b:Bill?):ByteArray {
    val rows=mutableListOf(c.shop,c.info)
    if(b==null)rows.add("MINIPOS TEST K80 - 123.456 d")
    else{
        rows.add("HOA DON #"+b.id)
        rows.add(b.time.stamp())
        rows.add(b.buyer)
        for(l in b.lines){
            rows.add(l.item.name)
            rows.add("${l.qty} x ${l.item.price.money()} = ${l.amount.money()}")
        }
        rows.add("Tien hang: "+b.goods.money())
        rows.add("Giam gia: "+b.discount.money())
        rows.add("Phi giao: "+b.ship.money())
        rows.add("TONG: "+b.total.money())
        rows.add(b.note)
    }
    rows.add(c.footer)
    return rows.filter{it.isNotBlank()}.joinToString("\n",postfix="\n"){s->
        java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFD)
            .replace('đ','d').replace('Đ','D').filter{it in ' '..'~'}.chunked(42).joinToString("\n")
    }.toByteArray(Charsets.US_ASCII)
}
@Suppress("DEPRECATION")
fun printerSocket(ctx:Context,addr:InetSocketAddress):Socket {
    if(addr.address?.isSiteLocalAddress==true){
        val cm=ctx.getSystemService(android.net.ConnectivityManager::class.java)
        val wifi=cm.allNetworks.firstOrNull{net->
            cm.getNetworkCapabilities(net)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)==true &&
            cm.getLinkProperties(net)?.routes?.any{!it.isDefaultRoute && it.matches(addr.address)}==true
        }
        if(wifi!=null)return wifi.socketFactory.createSocket()
    }
    return Socket()
}
// TSPL on continuous 203 dpi stock. BITMAP width is measured in bytes.
// Never embed customer-supplied text in the command language.
private fun sendTspl(out:OutputStream,image:Bitmap){
    val stride=image.width/8
    val heightMm=(image.height+7)/8+4
    fun command(s:String)=out.write(s.toByteArray(Charsets.US_ASCII))
    command("SIZE ${image.width/8} mm,$heightMm mm\r\nGAP 0 mm,0 mm\r\nDIRECTION 1\r\nREFERENCE 0,0\r\nCLS\r\n")
    command("BITMAP 0,8,$stride,${image.height},0,")
    val pixels=IntArray(image.width)
    val row=ByteArray(stride)
    val buffered=BufferedOutputStream(out,4096)
    repeat(image.height){y->
        image.getPixels(pixels,0,image.width,0,y,image.width,1)
        row.fill((-1).toByte())
        for(x in pixels.indices)if(Color.red(pixels[x])<150){
            row[x/8]=(row[x/8].toInt() xor (128 shr (x%8))).toByte()
        }
        buffered.write(row)
    }
    buffered.flush()
    command("\r\nPRINT 1,1\r\n")
}

fun systemPrint(ctx:Context,c:Config,b:Bill?){
    val helper=androidx.print.PrintHelper(ctx)
    helper.scaleMode=androidx.print.PrintHelper.SCALE_MODE_FIT
    helper.colorMode=androidx.print.PrintHelper.COLOR_MODE_MONOCHROME
    helper.orientation=androidx.print.PrintHelper.ORIENTATION_PORTRAIT
    helper.printBitmap("MiniPOS "+(b?.id?:"K80"),receipt(c,b))
}

fun printBill(ctx:Context,c:Config,b:Bill?):String {
    require(validIp(c.ip)){"Nhập IP máy in trong Cài đặt"}
    val image=if(c.mode==2)null else receipt(c,b)
    val address=InetSocketAddress(c.ip,c.port)
    // Reconnect only before sending the first byte. A write error is ambiguous.
    for(attempt in 1..2){
        printerSocket(ctx,address).use { s ->
            try { s.tcpNoDelay=true;s.connect(address,4500) }
            catch(e:IOException){
                if(attempt==2)error("${c.ip}:${c.port} • "+when(e){is SocketTimeoutException->"Hết thời gian chờ";is ConnectException->"Không mở được cổng";else->e.message})
                Thread.sleep(400)
                return@use
            }
            val timeout=timer.schedule(Runnable{runCatching{s.close()}},25,TimeUnit.SECONDS)
            try {
                val out=s.getOutputStream()
                if(c.mode==3){
                    sendTspl(out,requireNotNull(image))
                }else{
                out.write(byteArrayOf(27,64))
                Thread.sleep(100)
                if(image==null)out.write(plain(c,b))
                else if(c.mode==0)sendStripes(out,image)
                else {
                val w=image.width/8
                val pixels=IntArray(image.width)
                for(top in 0 until image.height step 24){
                    val h=minOf(24,image.height-top)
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
                    out.write(packet);Thread.sleep(35)
                }
                }
                out.write(byteArrayOf(10,10,10,10,10))
                if(c.cut)out.write(byteArrayOf(29,86,1))
                }
                out.flush()
                Thread.sleep(350)
                return "Đã gửi tới máy in. Kiểm tra giấy trước khi in lại"
            } catch(e:IOException){error("Gửi gián đoạn. Kiểm tra bill trước khi in lại")}
            finally {timeout.cancel(false)}
        }
    }
    error("Máy in không phản hồi")
}
