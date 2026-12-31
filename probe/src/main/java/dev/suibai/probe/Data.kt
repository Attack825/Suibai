package dev.suibai.probe

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.room.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.channels.Channel
import java.util.UUID

@Entity(tableName="manuscripts")
data class Script(@PrimaryKey val id:String=UUID.randomUUID().toString(),val title:String="我的文稿",val body:String="",val rank:Long=System.currentTimeMillis())

@Dao interface Scripts {
    @Query("SELECT * FROM manuscripts ORDER BY rank DESC") suspend fun all():List<Script>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(items:List<Script>)
    @Query("DELETE FROM manuscripts WHERE id=:id") suspend fun delete(id:String)
}
@Database(entities=[Script::class],version=1)
abstract class SuibaiDatabase:RoomDatabase(){abstract fun scripts():Scripts}

data class Style(val size:Int=31,val gap:Int=10,val opacity:Int=94,val font:Int=0,val tone:Int=0,val anchor:Int=12,val mirror:Boolean=false)
data class BoxSize(val x:Int=-1,val y:Int=-1,val w:Int=0,val h:Int=0)
data class Options(val mode:Int=0,val follow:Boolean=false,val speed:Int=220,val style:Style=Style(),
                   val portrait:BoxSize=BoxSize(),val landscape:BoxSize=BoxSize(),val asked:Boolean=false)
data class Workspace(val docs:List<Script>,val id:String,val options:Options){
    val current get()=docs.first{it.id==id}
}
private val Context.store by preferencesDataStore("preferences_v11")

internal class Repository private constructor(private val app:Context){
    companion object{
        @Volatile private var singleton:Repository?=null
        fun get(c:Context)=singleton ?: synchronized(this){ singleton ?: Repository(c.applicationContext).also{singleton=it} }
    }
    private val db=Room.databaseBuilder(app,SuibaiDatabase::class.java,"suibai-v11.db").build()
    private val dao=db.scripts()
    private val state=MutableStateFlow<Workspace?>(null)
    val data=state.asStateFlow()
    val error=MutableStateFlow<String?>(null)
    private val revisions=java.util.concurrent.ConcurrentHashMap<String,Long>()
    private val writes=Channel<suspend ()->Unit>(Channel.UNLIMITED)
    private val io=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    init {
        io.launch{
            try{load()}catch(e:Exception){error.value="读取失败，原稿已保留。请检查存储空间并重启。";return@launch}
            for(write in writes)try{write()}catch(e:Exception){error.value="自动保存失败，请勿退出，检查存储空间后重试"}
        }
    }
    private suspend fun load(){
        val legacy=app.getSharedPreferences("suibai",0)
        val entries=app.store.data.first().asMap().mapKeys{it.key.name}
        val old=entries.isEmpty()
        val prefs=if(old)legacy.all else entries
        fun num(k:String,d:Int)=prefs[k] as? Int ?: d
        fun rect(s:String)=BoxSize(num("winX"+s,-1),num("winY"+s,-1),num("winW"+s,0),num("winH"+s,0))
        val style=Style(num("size",31),num("gap",10),num("opacity",94),num("font",0),num("tone",0),num("anchor",12),prefs["mirror"]==true)
        val opt=Options(num("mode",0),prefs["floatVoice"]==true,num("speed",220),style,rect(""),rect("Landscape"),prefs["noticeAsked"]==true)
        val docs=db.withTransaction{
            if(dao.all().isEmpty()){
                val ids=legacy.getString("ids","first")!!.split(",").distinct()
                val text=mutableMapOf<String,String>()
                val file=app.getDatabasePath("scripts.db")
                if(file.exists()) SQLiteDatabase.openDatabase(file.path,null,SQLiteDatabase.OPEN_READONLY).use{source->
                    source.rawQuery("SELECT id,body FROM scripts",null).use{rows->
                        while(rows.moveToNext()) text[rows.getString(0)]=rows.getString(1)
                    }
                }
                dao.put(ids.mapIndexed{i,key->
                    val backup=if(key=="first")legacy.getString("draft","") else ""
                    Script(key,legacy.getString("name."+key,"我的文稿")!!,text[key] ?: legacy.getString("doc."+key,backup).orEmpty(),-i.toLong())
                })
            }
            dao.all()
        }
        val id=docs.find{it.id==prefs["current"]}?.id ?: docs.first().id
        val model=Workspace(docs,id,opt)
        if(old)persist(model)
        state.value=model
    }
    private suspend fun persist(m:Workspace)=app.store.edit{p->
        fun put(k:String,n:Int){p[intPreferencesKey(k)]=n}
        fun rect(s:String,b:BoxSize){put("winX"+s,b.x);put("winY"+s,b.y);put("winW"+s,b.w);put("winH"+s,b.h)}
        p[stringPreferencesKey("current")]=m.id
        with(m.options){
            put("mode",mode);put("speed",speed);p[booleanPreferencesKey("floatVoice")]=follow
            p[booleanPreferencesKey("noticeAsked")]=asked
            rect("",portrait);rect("Landscape",landscape)
            with(style){put("size",size);put("gap",gap);put("opacity",opacity);put("font",font);put("tone",tone);put("anchor",anchor);p[booleanPreferencesKey("mirror")]=mirror}
        }
    }
    // All UI events arrive on main. Persist them in order, outside the Activity lifetime.
    fun options(f:(Options)->Options){val m=state.value?:return;set(m.copy(options=f(m.options)))}
    private fun set(m:Workspace){state.value=m;writes.trySend{persist(m)}}
    fun select(id:String){val m=state.value?:return;set(m.copy(id=id))}
    fun save(doc:Script,open:Boolean=false){
        val m=state.value?:return
        val docs=if(m.docs.any{it.id==doc.id})m.docs.map{if(it.id==doc.id)doc else it} else listOf(doc)+m.docs
        state.value=m.copy(docs=docs)
        val version=revisions.merge(doc.id,1L){a,b->a+b}
        writes.trySend{
            if(revisions[doc.id]==version)dao.put(listOf(doc))
        }
        if(open)select(doc.id)
    }
    fun remove(doc:Script){
        val m=state.value?:return
        val rest=m.docs.filterNot{it.id==doc.id}.ifEmpty{listOf(Script())}
        writes.trySend{db.withTransaction{dao.delete(doc.id);if(m.docs.size==1)dao.put(rest)}}
        set(m.copy(docs=rest,id=if(m.id==doc.id)rest.first().id else m.id))
    }
}
internal class SuibaiModel(app:Application):AndroidViewModel(app){
    private val repo=Repository.get(app)
    fun options(f:(Options)->Options)=repo.options(f)
    fun save(doc:Script,open:Boolean=false)=repo.save(doc,open)
    fun select(id:String)=repo.select(id)
    fun remove(doc:Script)=repo.remove(doc)
    val error=repo.error
    fun read(m:Workspace,voice:Boolean){
        stop()
        reading.value=Session(getApplication<Application>(),m.current.body.trim(),voice,false,m.options.speed).also{it.start()}
    }
    val state=repo.data
    val data=state
    val reading=MutableStateFlow<Session?>(null)
    fun stop(){reading.value?.close();reading.value=null}
    override fun onCleared()=stop()
}

