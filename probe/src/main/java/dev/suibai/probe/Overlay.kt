package dev.suibai.probe

import android.accessibilityservice.AccessibilityService
import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.*
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.*
import androidx.savedstate.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

class Unlock:BroadcastReceiver(){
    override fun onReceive(c:Context,i:Intent){Overlay.active?.unlock()}
}
class Follow:AccessibilityService(){
    companion object{internal var active:Follow?=null}
    private var window:Overlay?=null
    override fun onServiceConnected(){active=this}
    override fun onAccessibilityEvent(event:AccessibilityEvent?){}
    override fun onInterrupt(){window?.dismiss()}
    internal fun show(m:Workspace){
        window?.dismiss()
        window=Overlay(this,m,true){window=null}.also{it.show()}
    }
    private fun detach(){window?.dismiss();if(active===this)active=null}
    override fun onUnbind(intent:Intent?):Boolean{detach();return super.onUnbind(intent)}
    override fun onDestroy(){detach();super.onDestroy()}
}
class Probe:Service(){
    private val scope=CoroutineScope(Dispatchers.Main.immediate+SupervisorJob())
    private var window:Overlay?=null
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onCreate(){
        super.onCreate()
        val nm=getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("float","悬浮提词",2))
        val n=Notification.Builder(this,"float").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("随白 悬浮提词").build()
        if(Build.VERSION.SDK_INT>=34)startForeground(42,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(42,n)
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
        scope.launch{
            val m=Repository.get(this@Probe).data.filterNotNull().first()
            if(m.current.body.isBlank()){stopSelf();return@launch}
            window?.dismiss()
            window=Overlay(this@Probe,m,false){stopSelf(startId)}.also{it.show()}
        }
        return START_NOT_STICKY
    }
    override fun onDestroy(){scope.cancel();window?.dismiss();super.onDestroy()}
}

internal class Overlay(private val c:Service,m:Workspace,voice:Boolean,private val done:()->Unit):
    SavedStateRegistryOwner,ViewModelStoreOwner {
    companion object{var active:Overlay?=null}
    private val registry=LifecycleRegistry(this)
    override val lifecycle:Lifecycle get()=registry
    override val viewModelStore=ViewModelStore()
    private val saved=SavedStateRegistryController.create(this)
    override val savedStateRegistry get()=saved.savedStateRegistry
    private val wm=c.getSystemService(WindowManager::class.java)
    private val nm=c.getSystemService(NotificationManager::class.java)
    private val repo=Repository.get(c)
    private val s=Session(c,m.current.body.trim(),voice,true,m.options.speed)
    private val view=ComposeView(c)
    private val screen get()=c.resources.displayMetrics
    private fun dp(n:Int)=(n*screen.density).toInt()
    private val wide get()=screen.widthPixels>screen.heightPixels
    private var frame=if(wide)m.options.landscape else m.options.portrait
    private val lp=WindowManager.LayoutParams(0,0,if(voice)WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY else WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT).apply{gravity=Gravity.TOP or Gravity.LEFT}
    var locked by mutableStateOf(false)
    var mini by mutableStateOf(false)
    private var closed=false
    private fun place(){
        val w=screen.widthPixels
        val h=(screen.heightPixels-dp(58)).coerceAtLeast(1)
        val width=(if(frame.w>0)frame.w else dp(350)).coerceIn(minOf(w,dp(282)),w)
        val height=(if(frame.h>0)frame.h else dp(340)).coerceIn(minOf(h,dp(260)),h)
        lp.width=if(mini)dp(66) else width;lp.height=if(mini)dp(60) else height
        lp.x=(if(frame.x<0)(w-width)/2 else frame.x).coerceIn(0,w-width)
        lp.y=(if(frame.y<0)dp(48) else frame.y).coerceIn(0,h-height)
        if(view.isAttachedToWindow)wm.updateViewLayout(view,lp)
    }
    fun show(){
        saved.performAttach();saved.performRestore(null)
        registry.currentState=Lifecycle.State.RESUMED
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        view.setViewTreeViewModelStoreOwner(this)
        view.setContent{Theme{ReaderScreen(s,repo,this){dismiss()}}}
        place()
        var landscape=wide
        view.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->
            if(wide!=landscape&&!closed){
                landscape=wide
                val o=repo.data.value!!.options
                frame=if(wide)o.landscape else o.portrait
                place()
            }
        }
        try{wm.addView(view,lp);active=this}
        catch(e:RuntimeException){toast("无法显示提词窗，请检查权限");dismiss()}
    }
    fun drag(dx:Int,dy:Int,resize:Boolean){
        frame=if(resize)BoxSize(lp.x,lp.y,maxOf(1,lp.width+dx),maxOf(1,lp.height+dy))
            else BoxSize(maxOf(0,lp.x+dx),maxOf(0,lp.y+dy),lp.width,lp.height)
        place()
    }
    fun save(){
        frame=BoxSize(lp.x,lp.y,lp.width,lp.height)
        repo.options{if(wide)it.copy(landscape=frame) else it.copy(portrait=frame)}
    }
    fun snap(right:Boolean){frame=frame.copy(x=if(right)screen.widthPixels else 0);place();save()}
    fun minimize(value:Boolean){mini=value;place()}
    private fun toast(text:String)=Toast.makeText(c,text,Toast.LENGTH_SHORT).show()
    fun lock(){
        if(!s.state.value.playing){toast("开始后再锁定");return}
        nm.createNotificationChannel(NotificationChannel("unlock","解锁提词窗",3))
        if(!nm.areNotificationsEnabled()||nm.getNotificationChannel("unlock").importance==0){toast("请先允许通知，以便解锁");return}
        val pi=PendingIntent.getBroadcast(c,56,Intent(c,Unlock::class.java),PendingIntent.FLAG_IMMUTABLE)
        nm.notify(56,Notification.Builder(c,"unlock").setSmallIcon(android.R.drawable.ic_lock_lock).setContentTitle("点此解锁 随白 提词窗").setContentIntent(pi).setOngoing(true).build())
        locked=true;lp.flags=lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;lp.alpha=.78f;place()
    }
    fun unlock(){
        if(!locked)return
        locked=false;lp.flags=lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        lp.alpha=1f;place();nm.cancel(56)
    }
    fun dismiss(){
        if(closed)return
        closed=true
        if(active===this)active=null
        if(locked)nm.cancel(56)
        s.close()
        registry.currentState=Lifecycle.State.DESTROYED
        if(view.isAttachedToWindow)wm.removeViewImmediate(view)
        view.disposeComposition();viewModelStore.clear();done()
    }
}
