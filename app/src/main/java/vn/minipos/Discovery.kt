package vn.minipos

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.net.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlin.coroutines.resume
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

data class FoundPrinter(val name:String,val ip:String,val port:Int,val kind:String){
    val raw get()=kind=="RAW"
}
private val protocols=mapOf("_pdl-datastream._tcp." to "RAW","_ipp._tcp." to "IPP",
    "_ipps._tcp." to "IPPS","_printer._tcp." to "LPR")

@Suppress("DEPRECATION")
private suspend fun resolve(manager:NsdManager,info:NsdServiceInfo):NsdServiceInfo? =
    suspendCancellableCoroutine { continuation ->
        manager.resolveService(info,object:NsdManager.ResolveListener{
            override fun onResolveFailed(service:NsdServiceInfo,code:Int){continuation.resume(null)}
            override fun onServiceResolved(service:NsdServiceInfo){continuation.resume(service)}
        })
    }

// Serialize resolution for phones that only allow one outstanding NSD lookup.
@Suppress("DEPRECATION")
suspend fun discover(ctx:Context,rawOnly:Boolean=false,found:(FoundPrinter)->Unit){
    val manager=ctx.getSystemService(Context.NSD_SERVICE) as NsdManager
    val lock=runCatching{
        val wifi=ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager
        wifi.createMulticastLock("MiniPOS-printer").apply{acquire()}
    }.getOrNull()
    val queue=Channel<Pair<NsdServiceInfo,String>>(64)
    val listeners=mutableListOf<NsdManager.DiscoveryListener>()
    val seen=mutableSetOf<Pair<String,String>>()
    try{
        for((type,kind) in protocols){
            if(rawOnly && kind!="RAW") continue
            val listener=object:NsdManager.DiscoveryListener{
                override fun onServiceFound(s:NsdServiceInfo){queue.trySend(s to kind)}
                override fun onServiceLost(s:NsdServiceInfo){}
                override fun onDiscoveryStarted(s:String){}
                override fun onDiscoveryStopped(s:String){}
                override fun onStartDiscoveryFailed(s:String,code:Int){
                    if(kind=="RAW")queue.close(IllegalStateException("Không mở được tìm kiếm Wi-Fi ($code)"))
                }
                override fun onStopDiscoveryFailed(s:String,code:Int){}
            }
            manager.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,listener)
            listeners.add(listener)
        }
        for((service,kind) in queue){
            if(!seen.add(service.serviceName to kind))continue
            val info=withTimeoutOrNull(2200L){resolve(manager,service)}?:continue
            val host=if(android.os.Build.VERSION.SDK_INT>=34)
                info.hostAddresses.firstOrNull{it is Inet4Address} else info.host
            if(host !is Inet4Address || host.isLoopbackAddress || host.isMulticastAddress || host.isAnyLocalAddress)continue
            if(info.port in 1..65535)found(FoundPrinter(service.serviceName,host.hostAddress?:continue,info.port,kind))
        }
    }finally{
        runCatching{lock?.release()}
        queue.close()
        listeners.forEach{runCatching{manager.stopServiceDiscovery(it)}}
    }
}

suspend fun checkPrinter(ctx:Context,c:Config):String=withContext(Dispatchers.IO){
    val address=InetSocketAddress(c.ip,c.port)
    val label="${c.ip}:${c.port}"
    try{
        printerSocket(ctx,address).use{it.connect(address,3500)}
        "Đã kết nối $label • Chưa gửi lệnh in"
    }catch(e:SocketTimeoutException){"Hết thời gian chờ $label"}
    catch(e:ConnectException){"Không mở được kết nối $label"}
    catch(e:Exception){"Lỗi $label • ${e.message}"}
}

@Composable
fun PrinterPicker(ctx:Context,known:Config,close:()->Unit,choose:(FoundPrinter)->Unit){
    val printers=remember{mutableStateListOf<FoundPrinter>()}
    var attempt by remember{mutableIntStateOf(0)}
    var status by remember{mutableStateOf("")}
    LaunchedEffect(attempt){
        printers.clear()
        status="Đang tìm trong mạng Wi-Fi…"
        try{
            withTimeoutOrNull(9000L){discover(ctx){if(it !in printers)printers.add(it)}}
            status=if(printers.isEmpty())"Chưa thấy máy in. Kiểm tra cùng Wi-Fi hoặc nhập IP và cổng thủ công." else "Đã tìm xong"
        }catch(e:CancellationException){throw e}
        catch(e:Exception){status=e.message?:"Không thể tìm máy in"}
    }
    AlertDialog(onDismissRequest=close,title={Text("Máy in Wi-Fi")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            if(validIp(known.ip) && known.port in 1..65535){
                Text("Địa chỉ đã nhập • ${known.ip}:${known.port}")
                Button({choose(FoundPrinter(known.printerName.orEmpty(),known.ip,known.port,"RAW"))}){
                    Text("Dùng IP này")
                }
            }
            Text(status)
            Text("Máy không quảng bá qua Wi-Fi? Quay lại và nhập IP trực tiếp.")
            printers.sortedByDescending{it.raw}.forEach{p->
                HorizontalDivider()
                Text(p.name)
                Text("${p.ip}:${p.port} • ${p.kind}")
                if(p.raw)Button({choose(p)}){Text("Dùng máy này")}
                else Text("Cổng này không nhận lệnh RAW. Hãy chọn cổng RAW của máy nếu có.")
            }
        }
    },confirmButton={TextButton({attempt++}){Text("Tìm lại")}},
        dismissButton={TextButton(close){Text("Quay lại")}})
}
