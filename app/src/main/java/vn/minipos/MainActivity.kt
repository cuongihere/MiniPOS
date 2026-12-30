package vn.minipos

import android.os.Bundle
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import com.google.gson.Gson
import kotlinx.coroutines.*
import java.time.LocalDate
import java.time.YearMonth

val Green=Color(0xff00695c)
val Ink=Color(0xff14342f)
val Paper=Color(0xfff4f7f6)
val Muted=Color(0xff526963)
class MainActivity:ComponentActivity(){
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme=lightColorScheme(primary=Green,background=Paper,onBackground=Ink,
                surface=Color.White,secondaryContainer=Color(0xffc2f2e3))){
                App(this)
            }
        }
    }
}
@Composable fun Field(label:String,v:String,num:Boolean=false,change:(String)->Unit){
    OutlinedTextField(v,{if(!num || (it.length<=10 && it.all{c->c in '0'..'9'}))change(it.take(130))},
        Modifier.fillMaxWidth(),label={Text(label)},singleLine=true,shape=RoundedCornerShape(14.dp),
        keyboardOptions=KeyboardOptions(keyboardType=if(num)KeyboardType.Number else KeyboardType.Text))
}
@Composable fun Panel(content:@Composable ColumnScope.()->Unit){
    Surface(shape=RoundedCornerShape(18.dp),modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp),content=content)
    }
}
@Composable fun PairRow(name:String,value:String="",strong:Boolean=false){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(name,Modifier.weight(1f),color=if(strong)Ink else Muted,fontWeight=if(strong)FontWeight.Bold else FontWeight.Normal)
        Text(value,color=Green,fontWeight=FontWeight.Bold,fontSize=if(strong)18.sp else 15.sp)
    }
}
@Composable fun Sheet(title:String,close:()->Unit,body:@Composable ColumnScope.()->Unit){
    Dialog(onDismissRequest=close){
        Surface(shape=RoundedCornerShape(22.dp)){
            Column(Modifier.fillMaxWidth().heightIn(max=640.dp).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement=Arrangement.spacedBy(9.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(title,Modifier.weight(1f),fontSize=20.sp,fontWeight=FontWeight.Bold)
                    IconButton(close){Icon(Icons.Default.Close,"Đóng")}
                }
                body()
            }
        }
    }
}
@Composable fun Action(label:String,enabled:Boolean=true,click:()->Unit){
    Button(click,Modifier.fillMaxWidth().heightIn(min=50.dp),enabled=enabled,shape=RoundedCornerShape(14.dp)){Text(label)}
}
@Composable fun App(ctx:MainActivity){
    val db=remember{Store.open(ctx)}
    DisposableEffect(db){onDispose{db.close()}}
    val scope=rememberCoroutineScope()
    var book by remember{mutableStateOf<Book?>(null)}
    var failed by remember{mutableStateOf("")}
    LaunchedEffect(db){try{book=db.load()}catch(e:Exception){failed="Không đọc được kho. Giữ lại dữ liệu và kiểm tra bản sao lưu."}}
    val data=book?:run{
        Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){if(failed.isEmpty())CircularProgressIndicator() else Text(failed)}
        return
    }
    var tab by remember{mutableIntStateOf(0)}
    var page by remember{mutableStateOf("")}
    var query by remember{mutableStateOf("")}
    var selected by remember{mutableIntStateOf(0)}
    var detail by remember{mutableIntStateOf(0)}
    var edit by remember{mutableStateOf<Bill?>(null)}
    var cart by remember{mutableStateOf<Map<Int,Int>>(emptyMap())}
    var discount by remember{mutableStateOf("")}
    var ship by remember{mutableStateOf("")}
    var buyer by remember{mutableStateOf("")}
    var note by remember{mutableStateOf("")}
    var saving by remember{mutableStateOf(false)}
    var prices by remember{mutableStateOf<Map<Int,String>>(emptyMap())}
    var result by remember{mutableStateOf("")}
    var printing by remember{mutableStateOf(false)}
    var backup by remember{mutableStateOf<Book?>(null)}
    var month by remember{mutableStateOf(false)}
    var date by remember{mutableStateOf(LocalDate.now())}
    fun msg(s:String){Toast.makeText(ctx,s,Toast.LENGTH_LONG).show()}
    fun clearCart(){prices=emptyMap();cart=emptyMap();edit=null;discount="";ship="";buyer="";note="";query=""}
    fun close(){if(!saving)page=""}
    fun save(change:()->Book,done:()->Unit){
        if(saving)return
        saving=true
        scope.launch {
            try{
                val next=change()
                db.persist(next)
                book=next
                saving=false
                done()
            }catch(e:Exception){msg(e.message?:"Không lưu được")}
            finally{saving=false}
        }
    }
    fun print(b:Bill?,config:Config=data.config){
        if(printing){msg("Đang gửi bill");return}
        result="";printing=true
        scope.launch {
            try{result=PrinterQueue.send(ctx,config,b);msg(result)}
            catch(e:Exception){result=e.message?:"Lỗi máy in";msg(result)}
            finally{printing=false}
        }
    }
    val export=rememberLauncherForActivityResult(CreateDocument("application/json")){u->
        if(u!=null)scope.launch{
            try{
                withContext(Dispatchers.IO){checkNotNull(ctx.contentResolver.openOutputStream(u,"wt")).bufferedWriter().use{it.write(Gson().toJson(data))}}
                msg("Đã sao lưu")
            }catch(e:Exception){msg("Không ghi được bản sao")}
        }
    }
    val restore=rememberLauncherForActivityResult(OpenDocument()){u->
        if(u!=null)scope.launch{
            try{
                backup=withContext(Dispatchers.IO){checkNotNull(ctx.contentResolver.openInputStream(u)).bufferedReader().use{decode(it.readText())}}
                page="restore"
            }catch(e:Exception){msg("Tệp sao lưu không hợp lệ")}
        }
    }
    val lines=cart.map{(id,n)->Line((edit?.lines?.find{it.item.id==id}?.item?:data.item(id)).atPrice(prices[id]),n)}
    val draft=Bill(edit?.id?:data.bills.size+1,edit?.time?:System.currentTimeMillis(),lines,
        discount.toLongOrNull()?:0,ship.toLongOrNull()?:0,buyer,note)
    fun available(i:Item)=i.stock+(edit?.lines?.find{it.item.id==i.id}?.qty?:0)
    fun qty(i:Item,n:Int){
        if(n>available(i)){msg("Kho chỉ còn "+available(i));return}
        if(n<=0)prices=prices-i.id
        cart=if(n<=0)cart-i.id else cart+(i.id to n)
    }
    val tabs=listOf("Bán hàng","Kho","Hóa đơn","Báo cáo")
    val icons=listOf(Icons.Default.ShoppingCart,Icons.Default.List,Icons.Default.DateRange,Icons.Default.Info)
    BackHandler(page=="" && tab!=0){tab=0;query=""}
    Scaffold(Modifier.imePadding(),bottomBar={
        NavigationBar(containerColor=Color.White){
            tabs.forEachIndexed{n,t-> NavigationBarItem(tab==n,{tab=n;query=""},{Icon(icons[n],null)},label={Text(t,maxLines=1)})}
        }
    }){inset->
        Column(Modifier.fillMaxSize().padding(inset).padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Text(data.config.shop,color=Green,fontWeight=FontWeight.Bold,fontSize=13.sp,maxLines=1)
                    Text(if(tab==0 && edit!=null)"Sửa #"+edit?.id else tabs[tab],fontWeight=FontWeight.Bold,fontSize=26.sp)
                }
                if(tab==1)FilledTonalButton({selected=0;page="item"}){Text("+ Thêm hàng")}
                IconButton({page="settings"}){Icon(Icons.Default.Settings,"Cài đặt")}
            }
            if(printing)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(tab!=3)Field(if(tab==2)"Tìm số đơn, khách hàng" else "Tìm sản phẩm",query){query=it}
            when(tab){
                0,1->{
                    val products=data.items.filter{it.name.contains(query.trim(),true)}.sortedBy{it.name.lowercase()}
                    if(tab==1)PairRow("${data.items.size} mặt hàng • Vốn tồn",data.items.sumOf{it.cost*it.stock}.money())
                    LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        if(products.isEmpty())item{Panel{
                            Text(if(query.isEmpty())"Thêm sản phẩm đầu tiên để bắt đầu bán." else "Không có sản phẩm phù hợp.")
                            Action("Thêm sản phẩm"){selected=0;page="item"}
                        }}
                        items(products,key={it.id}){i->
                            val n=cart[i.id]?:0
                            Panel{
                                Row(verticalAlignment=Alignment.CenterVertically){
                                    Column(Modifier.weight(1f).clickable{
                                        if(tab==0)qty(i,n+1) else {selected=i.id;page="stock"}
                                    }){
                                        Text(i.name,fontWeight=FontWeight.Bold,fontSize=17.sp)
                                        Text((lines.find{it.item.id==i.id}?.item?:i).price.money(),color=Green,fontWeight=FontWeight.Bold)
                                        Text("Tồn ${i.stock}"+if(tab==1)"  •  Vốn "+i.cost.money() else "",color=Muted,fontSize=13.sp)
                                    }
                                    if(tab==0){
                                        if(n>0){
                                            IconButton({qty(i,n-1)}){Text("−",fontSize=26.sp)}
                                            TextButton({selected=i.id;page="qty"}){Text(n.toString())}
                                        }
                                        FilledIconButton({qty(i,n+1)},enabled=n<available(i)){Icon(Icons.Default.Add,"Thêm")}
                                    }else TextButton({selected=i.id;page="stock"}){Text("Nhập / Xuất")}
                                }
                            }
                        }
                    }
                    if(tab==0 && (cart.isNotEmpty() || edit!=null)){
                        Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.padding(bottom=8.dp)){
                            IconButton({page="clear"}){Icon(Icons.Default.Close,"Bỏ đơn")}
                            Box(Modifier.weight(1f)){Action("Xem đơn (${cart.values.sum()})   •   ${draft.total.money()}",cart.isNotEmpty()){page="pay"}}
                        }
                    }
                }
                2->{
                    val bills=data.bills.filter{it.buyer.contains(query,true)||it.id.toString().contains(query.removePrefix("#"))}
                    LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)){
                        if(bills.isEmpty())item{Text("Chưa có hóa đơn phù hợp")}
                        items(bills,key={it.id}){b->Box(Modifier.clickable{detail=b.id;page="detail"}){
                            Panel{
                                PairRow("#${b.id}  "+b.buyer,if(b.voided)"Đã hủy" else b.total.money(),true)
                                PairRow(b.time.stamp(),"${b.lines.sumOf{it.qty}} sản phẩm")
                            }
                        }}
                    }
                }
                3->{
                    val list=data.bills.filter{!it.voided && if(month)YearMonth.from(it.time.day())==YearMonth.from(date) else it.time.day()==date}
                    Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
                        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                            FilterChip(!month,{month=false;date=LocalDate.now()},{Text("Theo ngày")})
                            FilterChip(month,{month=true;date=LocalDate.now()},{Text("Theo tháng")})
                        }
                        Panel{
                            Row(verticalAlignment=Alignment.CenterVertically){
                                TextButton({date=if(month)date.minusMonths(1) else date.minusDays(1)}){Text("‹",fontSize=24.sp)}
                                Text(if(month)"Tháng ${date.monthValue}/${date.year}" else "${date.dayOfMonth}/${date.monthValue}/${date.year}",Modifier.weight(1f))
                                TextButton({date=if(month)date.plusMonths(1) else date.plusDays(1)}){Text("›",fontSize=24.sp)}
                            }
                            PairRow("Doanh thu sau giảm",list.sumOf{it.goods-it.discount}.money(),true)
                            PairRow("Giá vốn",list.sumOf{it.goods-it.discount-it.profit}.money())
                            PairRow("Thu hộ phí giao",list.sumOf{it.ship}.money())
                            PairRow("Số đơn",list.size.toString())
                            HorizontalDivider()
                            PairRow("Lãi gộp",list.sumOf{it.profit}.money(),true)
                        }
                        Panel{
                            PairRow("Sản phẩm đã bán","SL",true)
                            list.flatMap{it.lines}.groupBy{it.item.id}.forEach{(id,ls)->PairRow(data.item(id).name,ls.sumOf{it.qty}.toString())}
                        }
                    }
                }
            }
        }
    }
    val item=data.items.find{it.id==selected}
    val bill=data.bills.find{it.id==detail}
    when(page){
        "clear"->Sheet("Bỏ giỏ hàng?",::close){Action("Bỏ thay đổi"){clearCart();close()}}
        "qty"->if(item!=null)Sheet("Số lượng",::close){
            var value by remember{mutableStateOf(cart[selected].toString())}
            Field("Tối đa "+available(item),value,true){value=it}
            Action("Xác nhận"){val n=value.toIntOrNull();if(n!=null && n<=available(item)){qty(item,n);close()}else msg("Số lượng không hợp lệ")}
        }
        "item"->Sheet(if(item==null)"Thêm sản phẩm" else "Sửa sản phẩm",::close){
            var name by remember{mutableStateOf(item?.name?:query)}
            var cost by remember{mutableStateOf(item?.cost?.toString()?:"")}
            var price by remember{mutableStateOf(item?.price?.toString()?:"")}
            var n by remember{mutableStateOf("")}
            Field("Tên sản phẩm",name){name=it}
            Field("Giá vốn (đ)",cost,true){cost=it}
            Field("Giá bán (đ)",price,true){price=it}
            if(item==null)Field("Tồn ban đầu",n,true){n=it}
            Action("Lưu",!saving && name.isNotBlank() && price.isNotBlank() && cost.isNotBlank()){
                save({
                    val id=item?.id?:((data.items.maxOfOrNull{it.id}?:0)+1)
                    val next=data.save(Item(id,name.trim(),cost.toLong(),price.toLong(),item?.stock?:0))
                    if(item==null && n.isNotEmpty())next.adjust(id,n.toInt(),"Tồn đầu") else next
                }){query="";close()}
            }
        }
        "stock"->if(item!=null)Sheet(item.name,::close){
            var inbound by remember{mutableStateOf(true)}
            var amount by remember{mutableStateOf("")}
            var unit by remember{mutableStateOf(item.cost.toString())}
            var reason by remember{mutableStateOf("")}
            PairRow("Tồn hiện tại",item.stock.toString())
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                FilterChip(inbound,{inbound=true},{Text("Nhập")})
                FilterChip(!inbound,{inbound=false},{Text("Xuất")})
            }
            Field("Số lượng",amount,true){amount=it}
            if(inbound)Field("Giá nhập mỗi sản phẩm",unit,true){unit=it}
            Field("Ghi chú",reason){reason=it}
            Action(if(inbound)"Nhập kho" else "Xuất kho",!saving && (amount.toIntOrNull()?:0) in 1..999999 && (!inbound||unit.isNotBlank())){
                save({data.adjust(selected,amount.toInt()*(if(inbound)1 else -1),
                    (if(inbound)"Nhập "+unit.toLong().money() else "Xuất")+" "+reason,if(inbound)unit.toLong() else null)}){close()}
            }
            TextButton({page="item"}){Text("Sửa tên và giá")}
            HorizontalDivider()
            Text("Lịch sử kho",fontWeight=FontWeight.Bold)
            data.moves.filter{it.id==selected}.take(100).forEach{
                PairRow(it.reason,(if(it.delta>0)"+" else "")+"${it.delta} → ${it.after}")
                Text(it.time.stamp(),fontSize=12.sp,color=Muted)
            }
        }
        "pay"->Sheet("Xác nhận đơn",::close){
            lines.forEach{line->
                val id=line.item.id
                PairRow("${line.qty} × "+line.item.name,line.amount.money())
                Field("Đơn giá riêng (đ)",prices[id]?:line.item.price.toString(),true){
                    prices=prices+(id to it)
                }
            }
            val complete=prices.values.none{it.isBlank()}
            if(!complete)Text("Điền đơn giá hoặc nhập 0 để tặng.",color=Color.Red)
            HorizontalDivider()
            PairRow("Tiền hàng",draft.goods.money())
            Field("Khách hàng / SĐT",buyer){buyer=it}
            Field("Giảm giá (đ)",discount,true){discount=it}
            Field("Phí giao (đ)",ship,true){ship=it}
            Field("Ghi chú",note){note=it}
            PairRow("Tổng thu",draft.total.money(),true)
            fun submit(send:Boolean){
                val b=draft.copy(time=edit?.time?:System.currentTimeMillis())
                save({data.post(b)}){
                    clearCart();detail=b.id;page="detail"
                    if(send)print(b)
                }
            }
            Action("Lưu và in bill",complete && !saving && !printing){submit(true)}
            OutlinedButton({submit(false)},Modifier.fillMaxWidth(),enabled=complete && !saving){Text("Chỉ lưu đơn")}
        }
        "detail"->if(bill!=null)Sheet("Hóa đơn #${bill.id}",::close){
            Text(bill.time.stamp()+"  "+bill.buyer)
            bill.lines.forEach{PairRow(it.item.name+" · ${it.qty} × "+it.item.price.money(),it.amount.money())}
            PairRow("Giảm giá",bill.discount.money())
            PairRow("Phí giao",bill.ship.money())
            PairRow("Tổng thu",bill.total.money(),true)
            if(bill.note.isNotBlank())Text(bill.note)
            if(bill.voided)Text("Đã hủy và hoàn kho") else {
                Action(if(printing)"Đang gửi…" else "In lại",!printing){page="reprint"}
                OutlinedButton({runCatching{systemPrint(ctx,data.config,bill)}.onFailure{msg("Không mở được dịch vụ in")}},Modifier.fillMaxWidth()){Text("In qua Android")}
                OutlinedButton({runCatching{share(ctx,bill,receipt(data.config,bill))}.onFailure{msg("Không tạo được ảnh")}},Modifier.fillMaxWidth()){Text("Chia sẻ ảnh bill")}
                Row{
                    TextButton({
                        if(cart.isNotEmpty()||edit!=null)msg("Hoàn tất giỏ hàng trước khi sửa")
                        else{
                            edit=bill;cart=bill.lines.associate{it.item.id to it.qty}
                            discount=bill.discount.toString();ship=bill.ship.toString()
                            buyer=bill.buyer;note=bill.note;query="";tab=0;close()
                        }
                    }){Text("Sửa đơn")}
                    TextButton({page="cancel"},enabled=edit?.id!=bill.id && !printing){Text("Hủy đơn",color=Color(0xffad3529))}
                }
            }
        }
        "reprint"->if(bill!=null)Sheet("In lại #${bill.id}?",::close){
            Text("Kiểm tra giấy để tránh in hai lần.")
            Action("Gửi lại",!printing){page="detail";print(bill)}
        }
        "cancel"->if(bill!=null)Sheet("Hủy #${bill.id}?",::close){
            Text("Hàng sẽ được cộng lại vào kho. Đơn bị loại khỏi doanh thu.")
            Action("Hủy và hoàn kho",!saving){save({data.post(bill.copy(voided=true))}){close()}}
        }
        "settings"->Sheet("Cài đặt",::close){
            var c by remember{mutableStateOf(data.config)}
            var port by remember{mutableStateOf(c.port.toString())}
            var searching by remember{mutableStateOf(false)}
            var checking by remember{mutableStateOf(false)}
            val settingsScope=rememberCoroutineScope()
            LaunchedEffect(Unit){
                result=""
                val name=c.printerName
                if(name!=null){
                    try{
                        withTimeoutOrNull(5500L){
                            discover(ctx,true){p->
                                if(!searching && c.printerName==name && p.name==name && (c.ip!=p.ip || port!=p.port.toString())){
                                    c=c.copy(ip=p.ip,port=p.port)
                                    port=p.port.toString()
                                    result="Đã tìm lại $name. Kiểm tra và lưu địa chỉ mới."
                                }
                            }
                        }
                    }catch(e:CancellationException){throw e}catch(_:Exception){}
                }
            }
            if(searching)PrinterPicker(ctx,c.copy(port=port.toIntOrNull()?:0),{searching=false}){p->
                searching=false
                c=c.copy(ip=p.ip,port=p.port,printerName=p.name.ifBlank{null})
                port=p.port.toString()
                result="Đã chọn ${p.ip}:${p.port}. Hãy in thử rồi lưu."
            }
            Text("Máy in Wi-Fi • K80",fontWeight=FontWeight.Bold)
            Action("Tìm máy in Wi-Fi",!checking && !printing){searching=true}
            c.printerName?.let{Text(it,color=Green)}
            Field("IP • ví dụ 192.168.1.50",c.ip){c=c.copy(ip=it.trim(),printerName=null);result=""}
            Field("Cổng TCP",port,true){port=it;c=c.copy(printerName=null);result=""}
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)){
                listOf("ESC *","Raster","Chữ","TSPL").forEachIndexed{index,label->
                    Surface(onClick={c=c.copy(mode=index);result=""},modifier=Modifier.weight(1f).heightIn(min=46.dp),
                        shape=RoundedCornerShape(10.dp),color=if(c.mode==index)Green else Paper){
                        Box(contentAlignment=Alignment.Center){Text(label,color=if(c.mode==index)Color.White else Ink,fontSize=13.sp)}
                    }
                }
            }
            val cfg=c.copy(port=port.toIntOrNull()?:0)
            val valid=cfg.port in 1..65535 && (c.ip.isEmpty()||validIp(c.ip))
            if(!valid)Text("Kiểm tra IP và cổng",color=Color.Red)
            val ready=valid && c.ip.isNotEmpty() && !printing && !checking
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                OutlinedButton({
                    checking=true
                    result=""
                    settingsScope.launch{
                        try{
                            val message=checkPrinter(ctx,cfg)
                            if(c.ip==cfg.ip && port.toIntOrNull()==cfg.port)result=message
                        }finally{checking=false}
                    }
                },Modifier.weight(1f),enabled=ready){Text(if(checking)"Đang kiểm tra…" else "Kiểm tra kết nối")}
                Button({print(null,cfg)},enabled=ready){Text(if(printing)"Đang gửi…" else "In thử")}
            }
            Text(when(c.mode){3->"TSPL • K80 giấy liên tục, 203 dpi. Không dùng cho tem có khe.";2->"In chữ không dấu";else->"Máy dùng TSPL? Chọn TSPL rồi in thử."},fontSize=13.sp)
            if(result.isNotBlank())Text(result,color=Green)
            TextButton({runCatching{systemPrint(ctx,c,null)}.onFailure{msg("Không mở được dịch vụ in")}}){Text("In thử qua Android")}
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                listOf(576,512).forEach{w->FilterChip(c.width==w,{c=c.copy(width=w)},{Text("$w điểm")})}
            }
            if(c.mode!=3)Row(verticalAlignment=Alignment.CenterVertically){
                Text("Cắt giấy",Modifier.weight(1f));Switch(c.cut,{c=c.copy(cut=it)})
            }
            Field("Tên cửa hàng",c.shop){c=c.copy(shop=it)}
            Field("Địa chỉ / điện thoại",c.info){c=c.copy(info=it)}
            Field("Cuối bill",c.footer){c=c.copy(footer=it)}
            Action("Lưu cài đặt",valid && c.shop.isNotBlank() && !saving){save({data.copy(config=cfg)}){close()}}
            HorizontalDivider()
            Text("Dữ liệu • tệp chứa thông tin khách hàng, hãy lưu riêng tư.",color=Muted)
            TextButton({export.launch("MiniPOS-${LocalDate.now()}.json")}){Text("Sao lưu dữ liệu")}
            TextButton({restore.launch(arrayOf("*/*"))}){Text("Khôi phục từ tệp")}
        }
        "restore"->backup?.let{copy->Sheet("Thay dữ liệu?",::close){
            Text("Bản sao có ${copy.items.size} sản phẩm và ${copy.bills.size} đơn. Toàn bộ dữ liệu hiện tại và giỏ hàng sẽ bị thay thế.")
            Action("Xác nhận khôi phục",!saving){save({copy}){clearCart();backup=null;close()}}
        }}
    }
}
