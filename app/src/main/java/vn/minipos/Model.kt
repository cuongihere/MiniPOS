package vn.minipos

import java.text.NumberFormat
import java.util.Locale
import java.time.*

fun Item.atPrice(value:String?)=copy(price=value?.toLongOrNull()?:price)
fun Long.money() = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(this) + " đ"
fun Long.day(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()
data class Item(val id:Int, val name:String, val cost:Long, val price:Long, val stock:Int=0)
data class Line(val item:Item,val qty:Int) {
    val amount get() = item.price * qty
}
data class Bill(val id:Int, val time:Long, val lines:List<Line>, val discount:Long=0,
    val ship:Long=0,val buyer:String="",val note:String="",val voided:Boolean=false) {
    val goods get() = lines.sumOf { it.amount }
    val total get() = goods - discount + ship
    val profit get() = goods - discount - lines.sumOf { it.item.cost * it.qty }
}
data class Move(val id:Int,val time:Long,val delta:Int,val after:Int,val reason:String)
data class Config(val shop:String="MiniPOS",val info:String="",val footer:String="Cảm ơn quý khách!",
    val ip:String="",val port:Int=9100,val cut:Boolean=true,val width:Int=576,val mode:Int=0,val printerName:String?=null)
data class Book(val version:Int=1,val items:List<Item> = emptyList(),val bills:List<Bill> = emptyList(),
    val moves:List<Move> = emptyList(),val config:Config=Config()) {
    fun item(id:Int)=items.first{it.id==id}
    fun save(i:Item):Book {
        require(i.name.isNotBlank() && items.none{ it.id!=i.id && it.name.equals(i.name,true) }){"Tên trống hoặc đã có"}
        require(i.price in 0..9999999999L && i.cost in 0..9999999999L){"Giá không hợp lệ"}
        return copy(items=items.filterNot{it.id==i.id}+i)
    }
    fun adjust(id:Int,n:Int,reason:String,unit:Long?=null):Book {
        val i=item(id)
        val stock=i.stock+n
        require(stock in 0..999999){"Kiểm tra tồn kho của "+i.name}
        val cost=if(unit!=null && n>0) {
            require(unit in 0..9999999999L){"Sai giá nhập"}
            (i.cost*i.stock+unit*n+stock/2)/stock
        } else i.cost
        return save(i.copy(stock=stock,cost=cost)).copy(
            moves=listOf(Move(id,System.currentTimeMillis(),n,stock,reason))+moves)
    }
    // Reverse the original document before applying its replacement. Never mutate the source.
    fun post(b:Bill):Book {
        val old=bills.find{it.id==b.id}
        require(old?.voided!=true && (old!=null || b.id==bills.size+1 && !b.voided))
        require(b.lines.isNotEmpty() && b.lines.size<=100 && b.lines.all{it.qty in 1..999999})
        require(b.discount in 0..b.goods && b.ship in 0..9999999999L){"Kiểm tra giảm giá và phí giao"}
        var next=this
        old?.lines?.forEach { next=next.adjust(it.item.id,it.qty,if(b.voided)"Hủy #${b.id}" else "Hoàn sửa #${b.id}",it.item.cost) }
        if(!b.voided) b.lines.forEach { next=next.adjust(it.item.id,-it.qty,"Bán #${b.id}") }
        return next.copy(bills=(bills.filterNot{it.id==b.id}+b).sortedByDescending{it.id})
    }
    fun checked():Book {
        require(version==1 && config.shop.isNotBlank() && config.width in listOf(512,576) && config.port in 1..65535)
        require(config.ip.isEmpty() || validIp(config.ip))
        require(items.map{it.id}.distinct().size==items.size && items.all{it.id>0 && it.stock in 0..999999 && it.name.isNotBlank()})
        require(bills.map{it.id}.sorted()==(1..bills.size).toList())
        bills.forEach { b -> require(b.lines.isNotEmpty() && b.lines.all{l-> l.qty>0 && item(l.item.id).id>0} && b.total>=0) }
        moves.forEach { item(it.id); require(it.reason.isNotBlank()) }
        return this
    }
}
fun validIp(ip:String)=ip.split('.').let { p-> p.size==4 && p.all { it.matches(Regex("[0-9]{1,3}")) && it.toInt()<=255 } }
