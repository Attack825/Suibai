package dev.suibai.probe

import android.app.*
import android.content.*
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlin.math.ceil

internal val ink=Color(0xff141517)
internal val mint=Color(0xffd1fa69)
internal val muted=Color(0xffbcc1c6)
internal val paper=Color(0xff151619)
internal val tones=listOf(mint,Color(0xffffd981),Color(0xff95daff),Color(0xffffaeaf))
internal val curve=RoundedCornerShape(20.dp)
internal fun Style.text(small:Boolean):TextStyle{
    val spSize=size*(if(small).74f else 1f)
    return TextStyle(fontSize=spSize.sp,lineHeight=(spSize*1.3f+gap).sp,
        fontWeight=if(font==0)FontWeight.Bold else FontWeight.Normal,
        fontFamily=when(font){2->FontFamily.Serif;3->FontFamily.Monospace;else->FontFamily.Default})
}
@Composable internal fun Theme(content:@Composable ()->Unit){
    MaterialTheme(colorScheme=darkColorScheme(primary=lime,onPrimary=ink,background=paper,onBackground=pearl,surface=panelColor,
        onSurface=pearl,surfaceContainerHigh=panelColor,primaryContainer=lime,onSurfaceVariant=ash),content=content)
}
class Main:ComponentActivity(){
    private val vm by viewModels<SuibaiModel>()
    private var panel by mutableStateOf("")
    private var uri by mutableStateOf<Uri?>(null)
    private var returnOverlay=false
    private fun message(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    private val audio=registerForActivityResult(ActivityResultContracts.RequestPermission()){if(it)begin() else message("语音跟随需要麦克风权限")}
    private val test=registerForActivityResult(ActivityResultContracts.RequestPermission()){if(it)panel="试麦" else message("未获得麦克风权限")}
    private val notify=registerForActivityResult(ActivityResultContracts.RequestPermission()){begin()}
    private val video=registerForActivityResult(ActivityResultContracts.OpenDocument()){if(it!=null){uri=it;panel="音轨"}}
    private var screen by mutableStateOf("")
    private var snapshot by mutableStateOf<String?>(null)
    private val camera=registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){
        if(it.values.all{v->v}&&it.isNotEmpty()){Overlay.active?.dismiss();screen="拍摄"}
        else message("内置录像需要相机和麦克风权限")
    }
    private val document=registerForActivityResult(ActivityResultContracts.OpenDocument()){u->
        if(u!=null)lifecycleScope.launch{
            try{
                val doc=withContext(Dispatchers.IO){importScript(applicationContext,u)}
                vm.save(doc,true)
                message("已另存为新文稿")
            }catch(e:Exception){message(if(e is IllegalArgumentException)e.message.orEmpty().take(70) else "导入失败，请检查文件是否损坏或加密")}
        }
    }
    private fun open(tool:String){
        when(tool){
            "导入"->document.launch(arrayOf("text/*","application/pdf","application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
            "拍摄"->if(snapshot==null&&vm.state.value?.current?.body.isNullOrBlank())message("请先输入文稿") else camera.launch(arrayOf("android.permission.CAMERA","android.permission.RECORD_AUDIO"))
            else->panel=tool
        }
    }
    override fun onSaveInstanceState(out:Bundle){
        out.putString("screen",screen);out.putString("snapshot",snapshot)
        super.onSaveInstanceState(out)
    }
    private fun begin(){
        val m=vm.state.value?:return
        if(m.current.body.isBlank()){message("请先粘贴文稿或使用示例");return}
        val o=m.options
        val voice=o.mode==1||o.mode==2&&o.follow
        if(voice&&checkSelfPermission("android.permission.RECORD_AUDIO")!=0){audio.launch("android.permission.RECORD_AUDIO");return}
        if(o.mode==2&&Build.VERSION.SDK_INT>=33&&!o.asked){
            vm.options{it.copy(asked=true)};notify.launch("android.permission.POST_NOTIFICATIONS");return
        }
        Overlay.active?.dismiss()
        if(o.mode!=2){
            vm.read(m,voice)
        }else if(voice){
            if(Build.VERSION.SDK_INT<29){message("悬浮跟读需要 Android 10 及以上");return}
            val service=Follow.active
            if(service==null)panel="授权" else service.show(m)
        }else if(Settings.canDrawOverlays(this))startForegroundService(Intent(this,Probe::class.java))
        else panel="悬浮授权"
    }
    override fun onResume(){
        super.onResume()
        Overlay.active?.unlock()
        if(returnOverlay){returnOverlay=false;if(Settings.canDrawOverlays(this))begin()}
    }
    override fun onStop(){if(!isChangingConfigurations)vm.reading.value?.pause();if(panel=="试麦")panel="";super.onStop()}
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        screen=savedInstanceState?.getString("screen").orEmpty()
        snapshot=savedInstanceState?.getString("snapshot")
        enableEdgeToEdge(statusBarStyle=androidx.activity.SystemBarStyle.dark(0),navigationBarStyle=androidx.activity.SystemBarStyle.dark(0))
        setContent{Theme{
            val state by vm.state.collectAsStateWithLifecycle()
            val reading by vm.reading.collectAsStateWithLifecycle()
            val failure by vm.error.collectAsStateWithLifecycle()
            val m=state
            Surface(Modifier.fillMaxSize(),color=paper){
                Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding()){
                    when{
                        m!=null&&screen=="拍摄"->{
                            val doc=remember(snapshot){snapshot?.let{readSnapshot(this@Main,it)}?:m.current}
                            CameraScreen(doc,m.options,{screen="";snapshot=null},{screen="素材库"})
                        }
                        m!=null&&screen=="素材库"->Clips({screen="";snapshot=null}){id->
                            snapshot=id
                            open("拍摄")
                        }
                        reading!=null->{
                            BackHandler{vm.stop()}
                            ReaderScreen(reading!!,Repository.get(this@Main),null){vm.stop()}
                        }
                        m!=null->Home(m,vm,::open,::begin)
                        else->CircularProgressIndicator(Modifier.align(Alignment.Center))
                    }
                }
            }
            failure?.let{DialogBox("保存异常",{vm.error.value=null}){Text(it)}}
            val close={panel=""}
            when(panel){
                "文稿库"->m?.let{Library(it,vm,close)}
                "阅读样式"->m?.let{Styles(it.options.style,it.current.body.take(90),close){s->vm.options{it.copy(style=s)};close()}}
                "设置"->DialogBox("设置",close){
                    SettingRow("folder","本机素材库","回放、字幕与相册导出",mint){close();screen="素材库"}
                    SettingRow("mix","阅读样式与镜像","字体、颜色与提词位置",Color(0xffc3b5ff)){panel="阅读样式"}
                    SettingRow("mic","收音检测","试麦与视频音轨检查",peach){panel="收音检测"}
                }
                "收音检测"->DialogBox(panel,{panel="设置"}){
                    SettingRow("mic","拍前试麦","检测 5 秒，不保存录音",mint){
                        if(Overlay.active!=null)message("请先关闭悬浮窗") else test.launch("android.permission.RECORD_AUDIO")
                    }
                    SettingRow("play","检查视频音轨","从相册选择已录制的视频",peach){close();video.launch(arrayOf("video/*"))}
                    Text("使用系统相机时，先开悬浮窗，录像后再点跟读。请试录回放，若出现静音请改用内置拍摄或匀速悬浮。",color=muted,fontSize=14.sp)
                }
                "试麦","音轨"->AudioDialog(if(panel=="试麦")null else uri,close)
                "授权","悬浮授权"->{
                    val follow=panel=="授权"
                    val disconnected=follow&&Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                        .orEmpty().split(":").any{ComponentName.unflattenFromString(it)==ComponentName(this@Main,Follow::class.java)}
                    DialogBox(if(disconnected)"跟读服务已断开" else if(follow)"开启 随白 悬浮跟读" else "允许悬浮显示",close){
                        Text(if(disconnected)"系统已启用服务，但尚未连接。请稍后重试，如仍无法连接，请在无障碍设置中关闭并重新开启 随白 悬浮跟读。" else if(follow)"在无障碍设置中启用 随白 悬浮跟读，返回后再次打开。仅主动开始时用麦克风在本机跟读，不读取屏幕、不执行手势。请先试录回放确认相机收音。" else "允许 随白 显示在其他应用上层，返回后自动打开。")
                        Button(onClick={
                            close();returnOverlay=!follow
                            try{startActivity(if(follow)Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS) else Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+packageName)))}
                            catch(e:ActivityNotFoundException){returnOverlay=false;message("请从系统设置手动开启")}
                        }){Text("去设置")}
                    }
                }
            }
        }}
    }

    @Composable private fun Home(m:Workspace,repo:SuibaiModel,open:(String)->Unit,start:()->Unit){
        val d=m.current;val o=m.options
        var pending by remember{mutableStateOf<String?>(null)}
        var clear by remember{mutableStateOf(false)}
        fun edit(s:String)=repo.save(d.copy(body=s))
        fun insert(s:String){
            when{ s.isBlank()->message("请先复制文稿");d.body.isBlank()->edit(s);else->pending=s }
        }
        if(clear)ConfirmRemoval("清空当前文稿？","正文将被清空，文稿标题和已拍素材会保留。",{clear=false},"确认清空"){clear=false;edit("")}
        pending?.let{value->DialogBox("已有文稿",{pending=null}){
            TextButton(onClick={edit(d.body+"\n"+value);pending=null}){Text("追加到末尾")}
            TextButton(onClick={edit(value);pending=null}){Text("替换当前文稿")}
        }}
        Studio(m,repo,open,start,::edit,paste={
            val clip=getSystemService(android.content.ClipboardManager::class.java).primaryClip
            insert(if(clip!=null&&clip.itemCount>0)clip.getItemAt(0).text?.toString().orEmpty() else "")
        },sample={insert("今天，我们来聊聊怎么拍好一条口播视频。\n先把手机放到和眼睛一样高的位置，再让镜头靠近窗户。\n自然光落在脸上，画面就会柔和很多。")},clear={clear=true})
    }
}
