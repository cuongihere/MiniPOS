package vn.minipos
import org.junit.Test
import org.junit.Assert.*

class LedgerTest {
    val stock=Book().save(Item(1,"Hoa",100,250)).adjust(1,10,"Đầu")
    val sale=Bill(1,0,listOf(Line(stock.item(1),3)),50,20)
    @Test fun saleAndVoid(){
        val sold=stock.post(sale)
        assertEquals(7,sold.item(1).stock)
        assertEquals(720L,sale.total)
        assertEquals(400L,sale.profit)
        val restored=sold.post(sale.copy(voided=true))
        assertEquals(10,restored.item(1).stock)
        assertTrue(runCatching{restored.post(sale)}.isFailure)
    }
    @Test fun customPrice(){
        val line=Line(stock.item(1).atPrice("230"),3)
        val b=sale.copy(lines=listOf(line))
        val sold=stock.post(b)
        assertEquals(660L,b.total)
        assertEquals(340L,b.profit)
        assertEquals(250L,sold.item(1).price)
        assertEquals(230L,sold.bills.first().lines.first().item.price)
        assertEquals(0L,stock.item(1).atPrice("0").price)
    }
    @Test fun weighted(){assertEquals(150L,stock.adjust(1,10,"Nhập",200).item(1).cost)}
    @Test fun edit(){
        val sold=stock.post(sale)
        val replacement=sale.copy(lines=listOf(Line(stock.item(1),9)))
        assertEquals(1,sold.post(replacement).item(1).stock)
        assertTrue(runCatching{sold.post(sale.copy(lines=listOf(Line(stock.item(1),11))))}.isFailure)
        assertEquals(7,sold.item(1).stock)
    }
    @Test fun backup(){
        val sold=stock.post(sale)
        assertEquals(sold,decode(com.google.gson.Gson().toJson(sold)))
        assertTrue(runCatching{decode("{}")}.isFailure)
    }
    @Test fun ip(){assertTrue(validIp("192.168.1.20"));assertFalse(validIp("123.256.1.2"))}
}