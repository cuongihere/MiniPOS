package vn.minipos

import android.content.Context
import androidx.room.*
import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Entity
data class Chunk(@PrimaryKey val seq:Int,val data:ByteArray)
@Dao
interface Ledger {
    @Query("SELECT * FROM Chunk ORDER BY seq") suspend fun read():List<Chunk>
    @Insert suspend fun write(rows:List<Chunk>)
    @Query("DELETE FROM Chunk") suspend fun clear()
}
@Database(entities=[Chunk::class],version=1,exportSchema=false)
abstract class Store:RoomDatabase(){
    abstract fun ledger():Ledger
    companion object {
        fun open(ctx:Context)=Room.databaseBuilder(ctx.applicationContext,Store::class.java,"pos.db").build()
    }
    suspend fun load():Book=withContext(Dispatchers.IO){
        val rows=ledger().read()
        if(rows.isEmpty())Book() else decode(java.io.ByteArrayOutputStream().apply{
            rows.forEach{write(it.data)}
        }.toByteArray().decodeToString())
    }
    suspend fun persist(book:Book)=withContext(Dispatchers.IO){
        val bytes=Gson().toJson(book).encodeToByteArray()
        val rows=(bytes.indices step 262144).map{Chunk(it,bytes.copyOfRange(it,minOf(it+262144,bytes.size)))}
        withTransaction {ledger().clear();ledger().write(rows)}
    }
}
fun decode(s:String):Book {
    val root=JsonParser.parseString(s).asJsonObject
    require(root.get("version")?.asInt==1 && listOf("items","bills","moves","config").all{root.has(it)}){"Không đúng bản sao MiniPOS"}
    return Gson().fromJson(root,Book::class.java).checked()
}
object PrinterQueue {
    private val lock=Mutex()
    suspend fun send(ctx:Context,config:Config,bill:Bill?)=withContext(Dispatchers.IO){lock.withLock{printBill(ctx,config,bill)}}
}
