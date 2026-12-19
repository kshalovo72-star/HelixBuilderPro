package ru.molniya.app

import android.os.Bundle
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.sceneview.SceneView
import io.github.sceneview.rememberModelInstance

private data class Section(val name:String,val detail:String,val glyph:String)
private val sections=listOf(
 Section("Задачи","Планы и чек-листы","task"),Section("Вылеты","Полёты и маршруты","flight"),
 Section("Погода","Условия и прогноз","weather"),Section("Карта","Точки и ориентиры","map"),
 Section("Статистика","Сводки и динамика","stats"),Section("Напоминания","События и уведомления","reminder"),
 Section("Оборудование","Состояние и обслуживание","equipment"),Section("Журнал","История работ","journal"),
 Section("RF LAB","Радиочастоты и расчёты","rf"),Section("Медиа","Фото и файлы","media"),
 Section("3D-студия","Модели и визуализация","studio"),Section("Гоша","Голосовой помощник","gosha"),Section("Настройки","Параметры приложения","settings")
)
class MainActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState)
  var importStatus by mutableStateOf<String?>(null)
  var pendingImport by mutableStateOf<ByteArray?>(null)
  val nativeStore = NativeStore(this)
  var backupPayload = ""
  val backupPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
   if (uri != null) try { contentResolver.openOutputStream(uri)?.use { it.write(backupPayload.toByteArray(Charsets.UTF_8)) } } catch (_: Exception) { }
  }
  val importPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
   if (uri != null) {
    try {
     val input = contentResolver.openInputStream(uri) ?: error("Не удалось открыть выбранный файл.")
     val bytes = BackupArchiveValidator.readBounded(input)
     val header = JSONObject(String(bytes, Charsets.UTF_8))
     importStatus = if (header.optString("format") == "molniya-native-backup") {
      require(header.optInt("version") == 1 && header.optJSONArray("tasks") != null && header.optJSONArray("flights") != null) { "Нативный архив повреждён или имеет неподдерживаемую версию." }
      pendingImport = bytes
      "Нативная резервная копия проверена. Задач: ${header.getJSONArray("tasks").length()}, вылетов: ${header.getJSONArray("flights").length()}."
     } else {
      val report = BackupArchiveValidator.validate(bytes)
      if (report.valid) {
       pendingImport = bytes
       report.message + "\nЗаписей localStorage: ${report.localStorageEntries}\nБаз IndexedDB: ${report.databases}\nХранилищ: ${report.objectStores}\nЗаписей: ${report.records}\nМедиафайлов: ${report.mediaFiles} (${report.mediaBytes / 1024} КБ)"
      } else "Проверка не пройдена: ${report.message}"
     }
    } catch (e: Exception) { importStatus = "Не удалось проверить архив: ${e.message ?: "ошибка чтения"}" }
   }
  }
  setContent{
   val colors=darkColorScheme(primary=androidx.compose.ui.graphics.Color(0xFFFFC928),secondary=androidx.compose.ui.graphics.Color(0xFFFFE08A),background=androidx.compose.ui.graphics.Color(0xFF090909),surface=androidx.compose.ui.graphics.Color(0xFF171513),surfaceVariant=androidx.compose.ui.graphics.Color(0xFF29231A),onPrimary=androidx.compose.ui.graphics.Color(0xFF17120A))
   MaterialTheme(colorScheme=colors){
    var showSplash by remember { mutableStateOf(true) }
    if (showSplash) {
     LightningSplash(onFinished={ showSplash=false })
    } else Dashboard(
    store=nativeStore,
    onBackup={ backupPayload = NativeBackup.create(nativeStore); backupPicker.launch("Molniya-native-backup.json") },
    onImport={importPicker.launch(arrayOf("application/json","*/*"))}, importStatus=importStatus,
    pendingImport=pendingImport,
    onConfirmImport={ try { val result = NativeBackup.restore(pendingImport!!, nativeStore); importStatus = result; pendingImport = null } catch (e: Exception) { importStatus = "Импорт не выполнен: ${e.message}"; pendingImport = null } },
    onCancelImport={ pendingImport = null }
   )}
  }
 }
}
@Composable private fun LightningSplash(onFinished:()->Unit) {
 val progress= remember { Animatable(0f) }
 val fade= remember { Animatable(1f) }
 LaunchedEffect(Unit) {
  progress.animateTo(1f, animationSpec=tween(durationMillis=1550))
  delay(650)
  fade.animateTo(0f, animationSpec=tween(durationMillis=380))
  onFinished()
 }
 val gold=Color(0xFFFFC52E)
 val pale=Color(0xFFFFF4D6)
 Box(Modifier.fillMaxSize().background(Color(0xFF030405)),contentAlignment=Alignment.Center) {
  Canvas(Modifier.fillMaxSize()) {
   val p=progress.value.coerceIn(0f,1f)
   val cx=size.width/2f; val cy=size.height/2f
   val radius=size.minDimension*.28f
   val travel=(1f-p)*radius*1.15f
   val ringAlpha=(p*.95f).coerceIn(0f,1f)
   drawCircle(gold.copy(alpha=ringAlpha*.10f),radius*1.55f,Offset(cx,cy))
   drawCircle(gold.copy(alpha=ringAlpha*.72f),radius,Offset(cx,cy),style=Stroke(width=2.2.dp.toPx()))
   drawCircle(pale.copy(alpha=ringAlpha*.28f),radius*.88f,Offset(cx,cy),style=Stroke(width=1.dp.toPx()))
   for(i in 0 until 56) {
    val a=i*Math.PI/28.0
    val inner=radius*1.12f
    val outer=inner+(if(i%4==0) 12f else 4f)*density
    drawLine(gold.copy(alpha=ringAlpha*.62f),Offset(cx+kotlin.math.cos(a).toFloat()*inner,cy+kotlin.math.sin(a).toFloat()*inner),Offset(cx+kotlin.math.cos(a).toFloat()*outer,cy+kotlin.math.sin(a).toFloat()*outer),if(i%4==0) 2.dp.toPx() else 1.dp.toPx(),StrokeCap.Round)
   }
   fun lightning(side:Float) {
    val x=cx+side*travel
    val path=Path().apply {
     moveTo(x-side*radius*1.08f,cy-radius*.30f)
     lineTo(x-side*radius*.48f,cy-radius*.30f)
     lineTo(x-side*radius*.68f,cy+radius*.02f)
     lineTo(x-side*radius*.24f,cy+radius*.02f)
     lineTo(x,cy+radius*.42f)
     lineTo(x-side*radius*.10f,cy+radius*.10f)
     lineTo(x-side*radius*.52f,cy+radius*.10f)
     close()
    }
    val alpha=(.15f+p*.85f).coerceIn(0f,1f)
    drawPath(path,gold.copy(alpha=alpha*.24f),style=Stroke(width=20.dp.toPx(),cap=StrokeCap.Round,join=androidx.compose.ui.graphics.StrokeJoin.Round))
    drawPath(path,gold.copy(alpha=alpha),style=Stroke(width=7.dp.toPx(),cap=StrokeCap.Round,join=androidx.compose.ui.graphics.StrokeJoin.Round))
    drawPath(path,pale.copy(alpha=alpha),style=Stroke(width=2.dp.toPx(),cap=StrokeCap.Round,join=androidx.compose.ui.graphics.StrokeJoin.Round))
   }
   lightning(-1f); lightning(1f)
   val impact=((p-.78f)/.22f).coerceIn(0f,1f)
   val pulse=(1f-impact)*.72f
   drawCircle(Color.White.copy(alpha=pulse),radius=impact*radius*.72f,center=Offset(cx,cy))
   drawCircle(pale.copy(alpha=pulse*.8f),radius=impact*radius*.48f,center=Offset(cx,cy),style=Stroke(width=5.dp.toPx()))
  }
  Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(9.dp),modifier=Modifier.graphicsLayer {
   alpha=(((progress.value-.42f)/.32f).coerceIn(0f,1f))*fade.value
   scaleX=.86f+.14f*progress.value; scaleY=.86f+.14f*progress.value
  }) {
   Text("МОЛНИЯ",fontSize=34.sp,fontWeight=FontWeight.Black,letterSpacing=5.sp,color=pale)
   Box(Modifier.width(116.dp).height(2.dp).background(Brush.horizontalGradient(listOf(Color.Transparent,gold,Color.Transparent))))
   Text("СИСТЕМА АКТИВИРОВАНА",fontSize=9.sp,fontWeight=FontWeight.Bold,letterSpacing=2.3.sp,color=gold.copy(alpha=.9f))
  }
 }
}

@Composable private fun Dashboard(store: NativeStore,onBackup:()->Unit,onImport:()->Unit,importStatus:String?,pendingImport:ByteArray?,onConfirmImport:()->Unit,onCancelImport:()->Unit){
 var selected by remember{mutableStateOf("Обзор")}
 if (pendingImport != null) AlertDialog(
  onDismissRequest=onCancelImport,
  title={Text("Восстановить данные?")},
  text={Text("Архив прошёл проверку. Импорт заменит текущие нативные задачи и вылеты. Перед продолжением сохрани резервную копию текущих данных.")},
  confirmButton={TextButton(onClick=onConfirmImport){Text("Восстановить")}},
  dismissButton={TextButton(onClick=onCancelImport){Text("Отмена")}}
 )
 val nav=listOf("Обзор","Меню","Задачи","Вылеты")
 Scaffold(containerColor=MaterialTheme.colorScheme.background,bottomBar={
  NavigationBar(containerColor=androidx.compose.ui.graphics.Color(0xFF100E0B),modifier=Modifier.height(64.dp)){
   nav.forEach{n->NavigationBarItem(selected==n,{selected=n},
    icon={TechIcon(when(n){"Обзор"->"home";"Задачи"->"task";"Вылеты"->"flight";"Меню"->"studio";else->"gosha"},Modifier.size(22.dp),if(selected==n) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha=.65f))},
    label={Text(n,fontSize=10.sp)},alwaysShowLabel=true)}
  }
 }){ pad->
  AnimatedContent(targetState=selected, transitionSpec={ (fadeIn(tween(240))+slideInHorizontally(tween(240)){it/12}) togetherWith (fadeOut(tween(160))+slideOutHorizontally(tween(160)){ -it/18 }) }, label="section-transition") { page ->
  LazyColumn(Modifier.fillMaxSize().padding(pad),contentPadding=PaddingValues(horizontal=14.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
   item{
    Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
    Row(verticalAlignment=Alignment.CenterVertically){
     Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
      Text("МОЛНИЯ",color=MaterialTheme.colorScheme.primary,fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=2.5.sp)
      Text(if(page=="Обзор")"Центр управления" else page,fontSize=23.sp,fontWeight=FontWeight.Bold)
     }
     Box(Modifier.size(42.dp).background(Brush.linearGradient(listOf(Color(0xFF3A2A0A),Color(0xFF17120A))),RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center){ TechIcon("bolt",Modifier.size(25.dp),MaterialTheme.colorScheme.primary) }
    }
    ClockPanel()
    }
   }
   if(page=="Меню"){
    item{
     Text("ВСЕ РАЗДЕЛЫ",color=MaterialTheme.colorScheme.primary,fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=1.6.sp)
     Text("Выбери нужный инструмент",fontSize=13.sp,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.65f))
    }
    items(sections.chunked(3)){group->
     Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
      group.forEach{section->MenuTile(section,Modifier.weight(1f)){selected=section.name}}
      repeat(3-group.size){Spacer(Modifier.weight(1f))}
     }
    }
    item{
     Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
      OutlinedButton(onClick=onBackup,modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=8.dp,vertical=8.dp)){Text("Резервная копия",fontSize=11.sp)}
      OutlinedButton(onClick=onImport,modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=8.dp,vertical=8.dp)){Text("Импорт архива",fontSize=11.sp)}
     }
    }
   }else if(page=="Задачи"){item{TaskScreen(store)}
   }else if(page=="Вылеты"){item{FlightScreen(store)}
   }else if(page=="Напоминания"||page=="Оборудование"||page=="Журнал"){item{RecordScreen(store,selected)}
   }else if(page=="Настройки"){item{SettingsScreen(onBackup,onImport)}
    }else if(page=="Гоша"){item{GoshaScreen(store,onNavigate={ destination -> selected=destination })}
   }else if(page=="3D-студия"){item{AntennaStudioScreen()}
   }else if(page=="Медиа"){item{MediaScreen(store)}
   }else if(page=="Карта"){item{NativeMapScreen()}
   }else if(page=="Погода"){item{WeatherScreen()}
   }else if(page=="RF LAB"){item{RfLabScreen()}
   }else if(page=="Статистика"){item{NativeStatsScreen(store)}
   }else if(page=="Обзор"){
    item { LightningHome(store=store,onNavigate={ destination -> selected=destination }) }
    if(importStatus!=null)item{Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant)){Text(importStatus,Modifier.padding(12.dp),fontSize=12.sp)}}
   }else{
    val section=sections.firstOrNull{it.name==selected}
    item{Card(shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
     Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
      Text(section?.glyph?:"⚡",fontSize=30.sp,color=MaterialTheme.colorScheme.primary)
      Text(section?.name?:selected,fontSize=21.sp,fontWeight=FontWeight.Bold)
      Text(section?.detail?:"Раздел приложения",color=MaterialTheme.colorScheme.onSurface.copy(alpha=.65f),fontSize=12.sp)
     }
    }}
    if(importStatus!=null)item{Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant)){Text(importStatus,Modifier.padding(12.dp),fontSize=12.sp)}}
   }

  }
 }
 }
 SnowfallOverlay(Modifier.fillMaxSize())
}
@Composable private fun LightningHome(store:NativeStore,onNavigate:(String)->Unit){
 Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
  Card(shape=RoundedCornerShape(24.dp),colors=CardDefaults.cardColors(containerColor=Color(0xFF080D16))){
   Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF18283B),Color(0xFF090B11),Color(0xFF171006)))).padding(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
    Row(verticalAlignment=Alignment.CenterVertically){
     Text("⚡",fontSize=26.sp,color=Color(0xFFFFC52E))
     Text("МОЛНИЯ",Modifier.weight(1f),fontSize=25.sp,fontWeight=FontWeight.Black,letterSpacing=2.sp,color=Color(0xFFEAF3FF))
     TechIcon("settings",Modifier.size(25.dp),Color(0xFFFFC52E))
    }
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
     MiniInfo("ПОГОДА","Снег","weather",Modifier.weight(1f))
     Gosha3DHero(Modifier.weight(1.25f).height(166.dp))
     MiniInfo("СИСТЕМА","На связи","gosha",Modifier.weight(1f))
    }
    Text("ТВОИ ИНСТРУМЕНТЫ",color=Color(0xFFFFC52E),fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=1.8.sp)
    val homeSections=listOf("Задачи","Карта","RF LAB","Статистика","Напоминания","Оборудование","Медиа","Гоша","Вылеты","3D-студия","Настройки","Погода")
    homeSections.chunked(3).forEach { group ->
     Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
      group.forEach { name ->
       val section=sections.firstOrNull{it.name==name}
       Card(Modifier.weight(1f).height(82.dp).clickable{onNavigate(name)},shape=RoundedCornerShape(14.dp),colors=CardDefaults.cardColors(containerColor=Color(0xFF111C2B))){
        Column(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF263B52),Color(0xFF0C111A),Color(0xFF211707)))).padding(7.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
         TechIcon(section?.glyph?: "bolt",Modifier.size(27.dp),Color(0xFFFFC52E))
         Spacer(Modifier.height(5.dp))
         Text(name,fontSize=10.sp,fontWeight=FontWeight.SemiBold,color=Color(0xFFEAF2FF),textAlign=TextAlign.Center,maxLines=1)
        }
       }
      }
     }
    }
   }
  }
  Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
   Metric("ЗАДАЧИ",store.tasks().count{!it.done}.toString(),"активных",Modifier.weight(1f))
   Metric("ВЫЛЕТЫ",store.flights().size.toString(),"в журнале",Modifier.weight(1f))
   Metric("ГОТОВО",store.tasks().count{it.done}.toString(),"выполнено",Modifier.weight(1f))
  }
 }
}
@Composable private fun MiniInfo(title:String,value:String,icon:String,modifier:Modifier){
 Column(modifier.background(Color(0xAA101923),RoundedCornerShape(13.dp)).padding(8.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
  TechIcon(icon,Modifier.size(19.dp),Color(0xFF72CFFF))
  Text(title,fontSize=8.sp,fontWeight=FontWeight.Bold,color=Color(0xFFFFC52E))
  Text(value,fontSize=11.sp,fontWeight=FontWeight.SemiBold,color=Color.White)
 }
}
@Composable private fun Gosha3DHero(modifier:Modifier=Modifier){
 val pulse= rememberInfiniteTransition(label="gosha-glow")
 val glow by pulse.animateFloat(.35f,.9f,infiniteRepeatable(tween(1300),RepeatMode.Reverse),label="glow")
 Box(modifier,contentAlignment=Alignment.Center){
  Canvas(Modifier.fillMaxSize()){
   val cx=size.width/2f; val cy=size.height*.52f
   drawCircle(Color(0xFF168DFF).copy(alpha=.12f*glow),size.minDimension*.48f,Offset(cx,cy))
   drawCircle(Color(0xFF42BFFF).copy(alpha=.75f*glow),size.minDimension*.42f,Offset(cx,cy),style=Stroke(2.dp.toPx()))
   drawCircle(Color(0xFFFFB52E).copy(alpha=.75f),size.minDimension*.34f,Offset(cx,cy),style=Stroke(1.dp.toPx()))
   drawRoundRect(Brush.linearGradient(listOf(Color(0xFFE9F5FF),Color(0xFF6D849A),Color(0xFF17283B))),Offset(cx-size.width*.29f,cy-size.height*.28f),androidx.compose.ui.geometry.Size(size.width*.58f,size.height*.48f),androidx.compose.ui.geometry.CornerRadius(size.width*.13f))
   drawRoundRect(Color(0xFF06111F),Offset(cx-size.width*.235f,cy-size.height*.20f),androidx.compose.ui.geometry.Size(size.width*.47f,size.height*.27f),androidx.compose.ui.geometry.CornerRadius(size.width*.10f))
   drawCircle(Color(0xFF54D7FF),size.width*.035f,Offset(cx-size.width*.105f,cy-size.height*.07f))
   drawCircle(Color(0xFF54D7FF),size.width*.035f,Offset(cx+size.width*.105f,cy-size.height*.07f))
   drawArc(Color(0xFF54D7FF),20f,140f,false,Offset(cx-size.width*.10f,cy-size.height*.04f),androidx.compose.ui.geometry.Size(size.width*.20f,size.height*.12f),style=Stroke(2.dp.toPx()))
   drawRoundRect(Brush.linearGradient(listOf(Color(0xFFCFDFED),Color(0xFF425A70))),Offset(cx-size.width*.22f,cy+size.height*.22f),androidx.compose.ui.geometry.Size(size.width*.44f,size.height*.24f),androidx.compose.ui.geometry.CornerRadius(size.width*.08f))
   val bolt=Path().apply{moveTo(cx+size.width*.03f,cy+size.height*.24f);lineTo(cx-size.width*.035f,cy+size.height*.35f);lineTo(cx+size.width*.01f,cy+size.height*.35f);lineTo(cx-size.width*.02f,cy+size.height*.43f);lineTo(cx+size.width*.07f,cy+size.height*.31f);lineTo(cx+size.width*.025f,cy+size.height*.31f);close()}
   drawPath(bolt,Color(0xFFFFC52E))
  }
  Column(Modifier.align(Alignment.BottomCenter),horizontalAlignment=Alignment.CenterHorizontally){ Text("ГОША",fontSize=10.sp,fontWeight=FontWeight.Black,letterSpacing=1.5.sp,color=Color(0xFF8EDFFF)) }
 }
}
@Composable private fun SettingsScreen(onBackup:()->Unit,onImport:()->Unit){
 Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
  Text("НАСТРОЙКИ ПРИЛОЖЕНИЯ",color=MaterialTheme.colorScheme.primary,fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=1.4.sp)
  Card(shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
   Column(Modifier.fillMaxWidth().padding(15.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
     TechIcon("settings",Modifier.size(25.dp),MaterialTheme.colorScheme.primary)
     Text("Общие параметры",fontWeight=FontWeight.Bold,fontSize=16.sp)
    }
    Text("Оформление приложения и служебные параметры будут собраны здесь.",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.65f))
   }
  }
  Text("ДАННЫЕ",color=MaterialTheme.colorScheme.primary,fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=1.4.sp)
  Card(shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
   Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
     TechIcon("journal",Modifier.size(22.dp),MaterialTheme.colorScheme.primary)
     Column(Modifier.weight(1f)){
      Text("Резервная копия",fontWeight=FontWeight.SemiBold)
      Text("Сохранить данные приложения",fontSize=11.sp,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.6f))
     }
     TextButton(onClick=onBackup){Text("Экспорт")}
    }
    Divider(color=MaterialTheme.colorScheme.onSurface.copy(alpha=.08f))
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
     TechIcon("media",Modifier.size(22.dp),MaterialTheme.colorScheme.primary)
     Column(Modifier.weight(1f)){
      Text("Восстановление",fontWeight=FontWeight.SemiBold)
      Text("Загрузить сохранённую копию",fontSize=11.sp,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.6f))
     }
     TextButton(onClick=onImport){Text("Импорт")}
    }
   }
  }
 }
}
@Composable private fun QuickAction(icon:String,title:String,subtitle:String,modifier:Modifier,onClick:()->Unit){
 Card(modifier.clickable{onClick()},shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
  Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically){
   Box(Modifier.size(38.dp).background(MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){
    TechIcon(icon,Modifier.size(23.dp),MaterialTheme.colorScheme.primary)
   }
   Column(Modifier.weight(1f).padding(start=9.dp)){
    Text(title,fontSize=13.sp,fontWeight=FontWeight.SemiBold)
    Text(subtitle,fontSize=10.sp,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.58f))
   }
  }
 }
}
@Composable private fun Metric(title:String,value:String,sub:String,modifier:Modifier){
 Card(modifier,shape=RoundedCornerShape(17.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
  Column(Modifier.padding(11.dp)){Text(title,color=MaterialTheme.colorScheme.primary,fontSize=9.sp,fontWeight=FontWeight.Bold);Text(value,fontSize=21.sp,fontWeight=FontWeight.Bold);Text(sub,fontSize=9.sp,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.55f))}
 }
}
@Composable private fun TechIcon(name:String,modifier:Modifier=Modifier,color:Color=MaterialTheme.colorScheme.primary) {
 Canvas(modifier) {
  val w=size.width; val h=size.height; val sw=(w*.075f).coerceAtLeast(1.6f)
  fun line(x1:Float,y1:Float,x2:Float,y2:Float,width:Float=sw){drawLine(color,Offset(x1*w,y1*h),Offset(x2*w,y2*h),width,StrokeCap.Round)}
  fun circle(x:Float,y:Float,r:Float,fill:Boolean=false){drawCircle(color,r*w,Offset(x*w,y*h),style=if(fill) androidx.compose.ui.graphics.drawscope.Fill else Stroke(sw))}
  when(name) {
   "bolt" -> { val p=Path().apply{moveTo(w*.57f,h*.05f);lineTo(w*.27f,h*.53f);lineTo(w*.48f,h*.53f);lineTo(w*.40f,h*.95f);lineTo(w*.76f,h*.40f);lineTo(w*.55f,h*.40f);close()};drawPath(p,color) }
   "task" -> { for(i in 0..2){val y=.25f+i*.25f;line(.38f,y,.78f,y);line(.12f,y,.19f,y+.07f);line(.19f,y+.07f,.31f,y-.07f)} }
   "flight" -> { val p=Path().apply{moveTo(w*.08f,h*.54f);lineTo(w*.92f,h*.12f);lineTo(w*.65f,h*.91f);lineTo(w*.49f,h*.60f);close()};drawPath(p,color,style=Stroke(sw,cap=StrokeCap.Round));line(.49f,.60f,.92f,.12f) }
   "weather" -> { circle(.42f,.42f,.20f);line(.42f,.08f,.42f,.16f);line(.42f,.68f,.42f,.78f);line(.08f,.42f,.17f,.42f);line(.68f,.42f,.79f,.42f);line(.68f,.70f,.83f,.83f) }
   "map" -> { val p=Path().apply{moveTo(w*.5f,h*.92f);cubicTo(w*.05f,h*.48f,w*.25f,h*.08f,w*.5f,h*.08f);cubicTo(w*.8f,h*.08f,w*.95f,h*.48f,w*.5f,h*.92f)};drawPath(p,color,style=Stroke(sw));circle(.5f,.39f,.10f) }
   "stats" -> {line(.12f,.9f,.12f,.12f);line(.12f,.9f,.9f,.9f);line(.25f,.72f,.43f,.52f);line(.43f,.52f,.61f,.62f);line(.61f,.62f,.84f,.25f,sw*1.3f);circle(.25f,.72f,.035f,true);circle(.43f,.52f,.035f,true);circle(.61f,.62f,.035f,true)}
   "reminder" -> {circle(.5f,.46f,.31f);line(.5f,.15f,.5f,.47f);line(.5f,.47f,.69f,.59f);line(.34f,.88f,.66f,.88f)}
   "equipment" -> {circle(.5f,.5f,.23f);circle(.5f,.5f,.08f);for(i in 0..7){val a=i*Math.PI/4;line(.5f+kotlin.math.cos(a).toFloat()*.30f,.5f+kotlin.math.sin(a).toFloat()*.30f,.5f+kotlin.math.cos(a).toFloat()*.43f,.5f+kotlin.math.sin(a).toFloat()*.43f)}}
   "journal" -> {line(.24f,.12f,.76f,.12f);line(.24f,.12f,.24f,.88f);line(.24f,.88f,.80f,.88f);for(i in 0..2)line(.38f,.34f+i*.20f,.70f,.34f+i*.20f)}
   "rf" -> {val p=Path().apply{moveTo(0f,h*.5f);cubicTo(w*.18f,h*.05f,w*.30f,h*.95f,w*.48f,h*.5f);cubicTo(w*.66f,h*.05f,w*.78f,h*.95f,w,h*.5f)};drawPath(p,color,style=Stroke(sw,cap=StrokeCap.Round))}
   "media" -> {line(.16f,.22f,.84f,.22f);line(.16f,.22f,.16f,.80f);line(.16f,.80f,.84f,.80f);line(.84f,.80f,.84f,.22f);circle(.36f,.42f,.07f,true);val p=Path().apply{moveTo(w*.22f,h*.72f);lineTo(w*.43f,h*.52f);lineTo(w*.58f,h*.66f);lineTo(w*.70f,h*.53f);lineTo(w*.82f,h*.72f);close()};drawPath(p,color,style=Stroke(sw))}
   "studio" -> {val p=Path().apply{moveTo(w*.5f,h*.08f);lineTo(w*.9f,h*.5f);lineTo(w*.5f,h*.92f);lineTo(w*.1f,h*.5f);close()};drawPath(p,color,style=Stroke(sw));line(.5f,.08f,.5f,.92f);line(.1f,.5f,.9f,.5f)}
   "gosha" -> {circle(.5f,.5f,.34f);circle(.5f,.5f,.19f);circle(.5f,.5f,.055f,true);line(.5f,.05f,.5f,.16f);line(.5f,.84f,.5f,.95f)}
   "home" -> {val p=Path().apply{moveTo(w*.1f,h*.48f);lineTo(w*.5f,h*.12f);lineTo(w*.9f,h*.48f);lineTo(w*.82f,h*.48f);lineTo(w*.82f,h*.88f);lineTo(w*.58f,h*.88f);lineTo(w*.58f,h*.62f);lineTo(w*.40f,h*.62f);lineTo(w*.40f,h*.88f);lineTo(w*.18f,h*.88f);lineTo(w*.18f,h*.48f);close()};drawPath(p,color,style=Stroke(sw,join=androidx.compose.ui.graphics.StrokeJoin.Round))}
  }
 }
}
@Composable private fun ClockPanel(){
 var now by remember { mutableStateOf(System.currentTimeMillis()) }
 LaunchedEffect(Unit){ while(true){ now=System.currentTimeMillis(); delay(1000) } }
 val time=java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.getDefault()).format(java.util.Date(now))
 val date=java.text.SimpleDateFormat("EEEE, d MMMM",java.util.Locale("ru")).format(java.util.Date(now))
 Card(shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=Color(0xFF17130B))){
  Row(Modifier.fillMaxWidth().padding(horizontal=15.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
   Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
    Text(time,fontSize=30.sp,fontWeight=FontWeight.Bold,letterSpacing=1.5.sp,color=Color(0xFFFFD66B))
    Text(date.replaceFirstChar{it.uppercase(java.util.Locale("ru"))},fontSize=12.sp,color=Color(0xFFD0C3A2))
   }
   Box(Modifier.size(42.dp).background(Color(0xFF30240E),RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center){
    TechIcon("reminder",Modifier.size(23.dp),Color(0xFFFFC52E))
   }
  }
 }
}
@Composable private fun SnowCap(modifier:Modifier=Modifier){
 val transition=rememberInfiniteTransition(label="snow-cap")
 val alpha by transition.animateFloat(.25f,.92f,infiniteRepeatable(tween(2100),RepeatMode.Reverse),label="snow-melt")
 Canvas(modifier){
  val p=Path().apply{
   moveTo(0f,size.height*.48f)
   quadraticTo(size.width*.22f,size.height*.10f,size.width*.43f,size.height*.42f)
   quadraticTo(size.width*.70f,size.height*.02f,size.width,size.height*.38f)
   lineTo(size.width,size.height*.68f)
   quadraticTo(size.width*.72f,size.height*.86f,size.width*.48f,size.height*.68f)
   quadraticTo(size.width*.20f,size.height*.92f,0f,size.height*.62f)
   close()
  }
  drawPath(p,Color(0xFFEAF6FF).copy(alpha=alpha))
  drawLine(Color.White.copy(alpha=alpha),Offset(size.width*.12f,size.height*.43f),Offset(size.width*.86f,size.height*.38f),1.2.dp.toPx(),StrokeCap.Round)
 }
}
@Composable private
fun SnowfallOverlay(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "real-snow")
    val fall by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 11000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "snow-fall"
    )
    val wind by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "snow-wind"
    )
    Canvas(modifier) {
        val flakes = 105
        for (i in 0 until flakes) {
            val seed = i * 7919
            val baseX = ((seed % 997) / 997f) * size.width
            val startY = ((seed * 13 % 991) / 991f)
            val speed = 0.48f + (i % 9) * 0.075f
            val progress = (startY + fall * speed) % 1.12f
            val sway = kotlin.math.sin((fall * 6.28318f * (1.2f + (i % 4) * .18f)) + i) * (5f + (i % 12) * 1.7f) * density
            val drift = wind * (12f + (i % 8) * 3f) * density
            val x = (baseX + sway + drift + size.width) % size.width
            val y = progress * size.height
            val radius = (0.8f + (i % 5) * 0.48f) * density
            val alpha = 0.38f + (i % 5) * 0.11f
            drawCircle(
                color = Color(0xFFF4F8FF).copy(alpha = alpha),
                radius = radius,
                center = Offset(x, y)
            )
            if (i % 11 == 0) {
                drawCircle(
                    color = Color.White.copy(alpha = alpha * 0.28f),
                    radius = radius * 2.4f,
                    center = Offset(x, y)
                )
            }
        }
    }
}
@Composable private fun MenuTile(section:Section,modifier:Modifier,onClick:()->Unit){
 Card(modifier.clickable{onClick()},shape=RoundedCornerShape(17.dp),
  colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
  Column(Modifier.fillMaxWidth().height(104.dp).padding(horizontal=6.dp,vertical=9.dp),
   horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
   Box(Modifier.size(42.dp).background(Color(0xFF30240E),RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center){
    TechIcon(section.glyph,Modifier.size(24.dp),Color(0xFFFFC52E))
    SnowCap(Modifier.fillMaxWidth().height(13.dp).align(Alignment.TopCenter))
   }
   Spacer(Modifier.height(7.dp))
   Text(section.name,fontSize=11.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
  }
 }
}
@Composable private fun SectionTile(section:Section,modifier:Modifier,onClick:()->Unit){
 Card(modifier.clickable{onClick()},shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
  Column(Modifier.fillMaxWidth().padding(13.dp)){Box(Modifier.size(38.dp).background(MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){TechIcon(section.glyph,Modifier.size(23.dp),MaterialTheme.colorScheme.primary)}
   Spacer(Modifier.height(9.dp));Text(section.name,fontWeight=FontWeight.SemiBold,fontSize=14.sp);Text(section.detail,fontSize=10.sp,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.55f))
  }
 }
}
@Composable private fun Graph(){
 val accent=MaterialTheme.colorScheme.primary;val grid=MaterialTheme.colorScheme.onSurface.copy(alpha=.12f)
 Canvas(Modifier.fillMaxWidth().height(126.dp)){
  for(i in 0..3){val y=size.height*i/3f;drawLine(grid,Offset(0f,y),Offset(size.width,y),1.dp.toPx())}
  val v=listOf(.28f,.43f,.36f,.67f,.52f,.82f,.72f);val pts=v.mapIndexed{i,x->Offset(size.width*i/6f,size.height*(1f-x))}
  for(i in 0 until pts.lastIndex){drawLine(accent.copy(alpha=.2f),pts[i],pts[i+1],8.dp.toPx(),cap=StrokeCap.Round);drawLine(accent,pts[i],pts[i+1],2.5.dp.toPx(),cap=StrokeCap.Round)}
  pts.forEach{drawCircle(accent,4.dp.toPx(),it)}
  drawRect(Brush.verticalGradient(listOf(accent.copy(alpha=.12f),accent.copy(alpha=0f))))
 }
}


@Composable private fun TaskScreen(store: NativeStore) {
    val tasks = remember { mutableStateListOf<NativeTask>().apply { addAll(store.tasks()) } }
    var area by remember { mutableStateOf("Все") }
    var editing by remember { mutableStateOf<NativeTask?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("МОИ ЗАДАЧИ", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("${tasks.count { !it.done }} активных из ${tasks.size}", fontSize = 13.sp)
            }
            Button(onClick = { editing = null; showEditor = true }) { Text("＋ Добавить") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("Все", "Полёты", "Обслуживание", "Ремонт", "Оборудование", "Личные", "Общие").forEachIndexed { index, label ->
                val key = listOf("Все", "flight", "maintenance", "repair", "equipment", "personal", "general")[index]
                FilterChip(area == key, { area = key }, label = { Text(label, fontSize = 10.sp) })
            }
        }
        val visibleTasks = tasks.filter { area == "Все" || it.area == area }
        if (visibleTasks.isEmpty()) Text("В этой категории пока задач нет.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
        visibleTasks.sortedWith(compareBy<NativeTask> { it.done }.thenBy { it.dueDate }).forEach { task ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = task.done, onCheckedChange = { checked ->
                        val index = tasks.indexOfFirst { it.id == task.id }
                        if (index >= 0) { tasks[index] = task.copy(done = checked); store.saveTasks(tasks) }
                    })
                    Column(Modifier.weight(1f).clickable { editing = task; showEditor = true }) {
                        Text(task.title, fontWeight = FontWeight.SemiBold)
                        Text("${task.priority} • ${task.dueDate.ifBlank { "Без срока" }}", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        if (task.notes.isNotBlank()) Text(task.notes, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
                    }
                    TextButton(onClick = { editing = task; showEditor = true }) { Text("Изменить") }
                }
            }
        }
    }
    if (showEditor) TaskEditor(initial = editing, defaultArea = if (area == "Все") "general" else area, onDismiss = { showEditor = false }, onSave = { updated ->
        val index = tasks.indexOfFirst { it.id == updated.id }
        if (index >= 0) tasks[index] = updated else tasks.add(updated)
        store.saveTasks(tasks); showEditor = false
    }, onDelete = { target ->
        tasks.removeAll { it.id == target.id }; store.saveTasks(tasks); showEditor = false
    })
}

@Composable private fun TaskEditor(initial: NativeTask?, defaultArea: String, onDismiss: () -> Unit, onSave: (NativeTask) -> Unit, onDelete: (NativeTask) -> Unit) {
    var title by remember(initial) { mutableStateOf(initial?.title ?: "") }
    var notes by remember(initial) { mutableStateOf(initial?.notes ?: "") }
    var priority by remember(initial) { mutableStateOf(initial?.priority ?: "Обычный") }
    var due by remember(initial) { mutableStateOf(initial?.dueDate ?: "") }
    var taskArea by remember(initial) { mutableStateOf(initial?.area ?: defaultArea) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (initial == null) "Новая задача" else "Редактировать задачу") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(title, { title = it }, label = { Text("Название") }, singleLine = true)
            OutlinedTextField(notes, { notes = it }, label = { Text("Заметки") }, minLines = 2)
            OutlinedTextField(due, { due = it }, label = { Text("Срок (например, 2026-12-25)") }, singleLine = true)
            Text("Приоритет")
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { listOf("Низкий","Обычный","Высокий").forEach { FilterChip(priority == it, { priority = it }, label = { Text(it) }) } }
            Text("Категория")
            Column { listOf("flight" to "Полёты", "maintenance" to "Обслуживание", "repair" to "Ремонт", "equipment" to "Оборудование", "personal" to "Личные", "general" to "Общие").forEach { (key, label) -> FilterChip(taskArea == key, { taskArea = key }, label = { Text(label) }) } }
        } },
        confirmButton = { TextButton(enabled = title.isNotBlank(), onClick = { onSave(NativeTask(initial?.id ?: System.currentTimeMillis(), title.trim(), notes, priority, due, initial?.done ?: false, taskArea)) }) { Text("Сохранить") } },
        dismissButton = { Row { if (initial != null) TextButton(onClick = { onDelete(initial) }) { Text("Удалить") }; TextButton(onClick = onDismiss) { Text("Отмена") } } }
    )
}

@Composable private fun FlightScreen(store: NativeStore) {
    val flights = remember { mutableStateListOf<NativeFlight>().apply { addAll(store.flights()) } }
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<NativeFlight?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("ЖУРНАЛ ВЫЛЕТОВ", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("${flights.size} записей • ${flights.sumOf { it.durationMinutes } / 60} ч полёта", fontSize = 13.sp)
            }
            Button(onClick = { editing = null; showEditor = true }) { Text("＋ Вылет") }
        }
        if (flights.isEmpty()) Text("Записей пока нет. Добавь первый вылет.")
        flights.sortedByDescending { it.date }.forEach { flight ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text(flight.date, fontWeight = FontWeight.SemiBold)
                    Text("${flight.durationMinutes} мин • ${flight.distanceKm} км", color = MaterialTheme.colorScheme.primary)
                    Text("Борт: ${flight.board.ifBlank { "—" }} • Пилот: ${flight.pilot.ifBlank { "—" }}")
                    Text("Место: ${flight.location.ifBlank { "—" }} • Статус: ${flight.status}", fontSize = 12.sp)
                    if (flight.notes.isNotBlank()) Text(flight.notes, fontSize = 12.sp)
                    Row {
                        TextButton(onClick = { editing = flight; showEditor = true }) { Text("Изменить") }
                        TextButton(onClick = { flights.remove(flight); store.saveFlights(flights) }) { Text("Удалить") }
                    }
                }
            }
        }
    }
    if (showEditor) FlightEditor(initial = editing, onDismiss = { showEditor = false }, onSave = { flight ->
        val i = flights.indexOfFirst { it.id == flight.id }
        if (i >= 0) flights[i] = flight else flights.add(flight)
        store.saveFlights(flights); showEditor = false
    })
}

@Composable private fun FlightEditor(initial: NativeFlight?, onDismiss: () -> Unit, onSave: (NativeFlight) -> Unit) {
    var date by remember(initial) { mutableStateOf(initial?.date ?: java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())) }
    var duration by remember(initial) { mutableStateOf((initial?.durationMinutes ?: 30).toString()) }
    var distance by remember(initial) { mutableStateOf((initial?.distanceKm ?: 0.0).toString()) }
    var notes by remember(initial) { mutableStateOf(initial?.notes ?: "") }
    var board by remember(initial) { mutableStateOf(initial?.board ?: "") }
    var pilot by remember(initial) { mutableStateOf(initial?.pilot ?: "") }
    var location by remember(initial) { mutableStateOf(initial?.location ?: "") }
    var status by remember(initial) { mutableStateOf(initial?.status ?: "Выполнено") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (initial == null) "Новый вылет" else "Редактировать вылет") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(date, { date = it }, label = { Text("Дата") }, singleLine = true)
            OutlinedTextField(duration, { duration = it.filter(Char::isDigit).take(5) }, label = { Text("Длительность, минут") }, singleLine = true)
            OutlinedTextField(distance, { distance = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.replace(',', '.') }, label = { Text("Дистанция, км") }, singleLine = true)
            OutlinedTextField(board, { board = it }, label = { Text("Борт / аппарат") }, singleLine = true)
            OutlinedTextField(pilot, { pilot = it }, label = { Text("Пилот") }, singleLine = true)
            OutlinedTextField(location, { location = it }, label = { Text("Место / маршрут") }, singleLine = true)
            Text("Статус")
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { listOf("Выполнено","Отменено","Перенесено").forEach { FilterChip(status == it, { status = it }, label = { Text(it, fontSize = 10.sp) }) } }
            OutlinedTextField(notes, { notes = it }, label = { Text("Заметки") }, minLines = 2)
        } },
        confirmButton = { TextButton(enabled = date.isNotBlank() && (duration.toIntOrNull() ?: 0) > 0 && (distance.toDoubleOrNull() ?: -1.0) >= 0, onClick = { onSave(NativeFlight(initial?.id ?: System.currentTimeMillis(), date, duration.toInt(), distance.toDouble(), notes, board, pilot, location, status)) }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

object NativeBackup {
    fun restore(bytes: ByteArray, store: NativeStore): String {
        require(bytes.isNotEmpty() && bytes.size <= BackupArchiveValidator.MAX_ARCHIVE_BYTES) { "Размер архива недопустим." }
        val root = JSONObject(String(bytes, Charsets.UTF_8))
        val format = root.optString("format")
        val restoredTasks = mutableListOf<NativeTask>()
        val restoredFlights = mutableListOf<NativeFlight>()
        val restoredRecords = linkedMapOf<String, List<NativeRecord>>()
        if (format == "molniya-native-backup") {
            require(root.optInt("version") == 1) { "Версия нативной копии не поддерживается." }
            val ta = root.optJSONArray("tasks") ?: JSONArray()
            for (i in 0 until ta.length()) {
                val o = ta.getJSONObject(i)
                restoredTasks += NativeTask(o.optLong("id", System.currentTimeMillis() + i), o.optString("title"),
                    o.optString("notes"), o.optString("priority", "Обычный"), o.optString("dueDate"),
                    o.optBoolean("done"), o.optString("area", "general"))
            }
            val savedRecords = root.optJSONObject("records")
            listOf("Напоминания", "Оборудование", "Журнал").forEach { section ->
                val array = savedRecords?.optJSONArray(section) ?: JSONArray()
                restoredRecords[section] = (0 until array.length()).mapNotNull { i ->
                    val o = array.optJSONObject(i) ?: return@mapNotNull null
                    NativeRecord(o.optLong("id"), o.optString("title"), o.optString("detail"), o.optString("date"), o.optBoolean("done"))
                }
            }
            val fa = root.optJSONArray("flights") ?: JSONArray()
            for (i in 0 until fa.length()) {
                val o = fa.getJSONObject(i)
                restoredFlights += NativeFlight(o.optLong("id", System.currentTimeMillis() + i), o.optString("date"),
                    o.optInt("durationMinutes"), o.optDouble("distanceKm"), o.optString("notes"),
                    o.optString("board"), o.optString("pilot"), o.optString("location"), o.optString("status", "Выполнено"))
            }
        } else {
            require(format == "molniya-backup" && root.optInt("version") == 1) { "Формат архива не поддерживается." }
            val validation = BackupArchiveValidator.validate(bytes)
            require(validation.valid) { validation.message }
            val local = root.getJSONObject("localStorage")
            fun jsonObject(value: Any?): JSONObject = when (value) {
                is JSONObject -> value
                is String -> JSONObject(value)
                else -> JSONObject()
            }
            val data = jsonObject(local.opt("zhuk"))
            val areaData = jsonObject(local.opt("molniyaTaskAreas"))
            val legacyTasks = data.optJSONArray("Задачи") ?: JSONArray()
            for (i in 0 until legacyTasks.length()) {
                val item = legacyTasks.opt(i)
                val title = if (item is JSONObject) item.optString("text", item.optString("title")) else item?.toString().orEmpty()
                if (title.isNotBlank()) restoredTasks += NativeTask(System.currentTimeMillis() + i, title,
                    if (item is JSONObject) item.optString("notes") else "", "Обычный", "", false, "general")
            }
            val areas = listOf("flight", "maintenance", "repair", "equipment", "personal", "general")
            areas.forEach { area ->
                val array = areaData.optJSONArray(area) ?: JSONArray()
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val title = item.optString("title")
                    if (title.isNotBlank()) restoredTasks += NativeTask(item.optLong("createdAt", System.currentTimeMillis()) + i,
                        title, item.optString("notes"), item.optString("priority", "Обычный"),
                        item.optString("due"), item.optBoolean("done"), area)
                }
            }
            listOf("Напоминания", "Нужды по оборудованию", "Журнал").forEach { legacyKey ->
                val section = if (legacyKey == "Нужды по оборудованию") "Оборудование" else legacyKey
                val array = data.optJSONArray(legacyKey) ?: JSONArray()
                val records = (0 until array.length()).mapNotNull { i ->
                    val item = array.opt(i)
                    val title = if (item is JSONObject) item.optString("text", item.optString("title")) else item?.toString().orEmpty()
                    if (title.isBlank()) null else NativeRecord(System.currentTimeMillis() + i, title,
                        if (item is JSONObject) item.optString("notes") else "", "", false)
                }
                restoredRecords[section] = records
            }
            val legacyFlights = data.optJSONArray("Вылеты") ?: JSONArray()
            for (i in 0 until legacyFlights.length()) {
                val o = legacyFlights.optJSONObject(i) ?: continue
                restoredFlights += NativeFlight(System.currentTimeMillis() + i, o.optString("d"),
                    o.optInt("duration"), o.optDouble("distance"), o.optString("n"),
                    o.optString("b"), o.optString("p"), o.optString("l"), o.optString("s", "Выполнено"))
            }
        }
        require(restoredTasks.all { it.title.isNotBlank() }) { "В архиве обнаружена задача без названия." }
        require(restoredFlights.all { it.durationMinutes >= 0 && it.distanceKm >= 0.0 }) { "В архиве обнаружены некорректные данные вылетов." }
        require(store.replaceAll(restoredTasks, restoredFlights, restoredRecords)) {
            "Не удалось записать восстановленные данные. Текущие записи не подтверждены как обновлённые."
        }
        val restoredRecordCount = restoredRecords.values.sumOf { it.size }
        return "Восстановлено: задач — ${restoredTasks.size}, вылетов — ${restoredFlights.size}, записей других разделов — $restoredRecordCount. Медиафайлы пока не импортируются."
    }

    fun create(store: NativeStore): String {
        val root = JSONObject().put("format", "molniya-native-backup").put("version", 1)
            .put("createdAt", java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).format(java.util.Date()))
        val tasks = JSONArray()
        store.tasks().forEach { tasks.put(JSONObject().put("id", it.id).put("title", it.title).put("notes", it.notes).put("priority", it.priority).put("dueDate", it.dueDate).put("done", it.done).put("area", it.area)) }
        val flights = JSONArray()
        store.flights().forEach { flights.put(JSONObject().put("id", it.id).put("date", it.date).put("durationMinutes", it.durationMinutes).put("distanceKm", it.distanceKm).put("notes", it.notes).put("board", it.board).put("pilot", it.pilot).put("location", it.location).put("status", it.status)) }
        val records = JSONObject()
        listOf("Напоминания", "Оборудование", "Журнал").forEach { section ->
            val array = JSONArray()
            store.records(section).forEach { array.put(JSONObject().put("id", it.id).put("title", it.title).put("detail", it.detail).put("date", it.date).put("done", it.done)) }
            records.put(section, array)
        }
        return root.put("tasks", tasks).put("flights", flights).put("records", records).toString(2)
    }
}


@Composable private fun RecordScreen(store: NativeStore, section: String) {
    val records = remember(section) { mutableStateListOf<NativeRecord>().apply { addAll(store.records(section)) } }
    var editing by remember { mutableStateOf<NativeRecord?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(section.uppercase(), color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("${records.size} записей", fontSize = 13.sp)
            }
            Button(onClick = { editing = null; showEditor = true }) { Text("＋ Добавить") }
        }
        if (records.isEmpty()) Text("Записей пока нет.")
        records.sortedByDescending { it.id }.forEach { record ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (section == "Напоминания") Checkbox(record.done, { checked ->
                        val i = records.indexOfFirst { it.id == record.id }
                        if (i >= 0) { records[i] = record.copy(done = checked); store.saveRecords(section, records) }
                    })
                    Column(Modifier.weight(1f).clickable { editing = record; showEditor = true }) {
                        Text(record.title, fontWeight = FontWeight.SemiBold)
                        if (record.date.isNotBlank()) Text(record.date, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp)
                        if (record.detail.isNotBlank()) Text(record.detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f))
                    }
                    TextButton(onClick = { editing = record; showEditor = true }) { Text("Изменить") }
                }
            }
        }
    }
    if (showEditor) {
        var title by remember(editing) { mutableStateOf(editing?.title ?: "") }
        var detail by remember(editing) { mutableStateOf(editing?.detail ?: "") }
        var date by remember(editing) { mutableStateOf(editing?.date ?: "") }
        AlertDialog(onDismissRequest = { showEditor = false }, title = { Text(if (editing == null) "Новая запись" else "Изменить запись") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Название") }, singleLine = true)
                OutlinedTextField(date, { date = it }, label = { Text(if (section == "Напоминания") "Дата / время" else "Дата") }, singleLine = true)
                OutlinedTextField(detail, { detail = it }, label = { Text("Описание / заметки") }, minLines = 3)
            } },
            confirmButton = { TextButton(enabled = title.isNotBlank(), onClick = {
                val value = NativeRecord(editing?.id ?: System.currentTimeMillis(), title.trim(), detail, date, editing?.done ?: false)
                val i = records.indexOfFirst { it.id == value.id }
                if (i >= 0) records[i] = value else records.add(value)
                store.saveRecords(section, records); showEditor = false
            }) { Text("Сохранить") } },
            dismissButton = { Row {
                if (editing != null) TextButton(onClick = { records.removeAll { it.id == editing!!.id }; store.saveRecords(section, records); showEditor = false }) { Text("Удалить") }
                TextButton(onClick = { showEditor = false }) { Text("Отмена") }
            } }
        )
    }
}

@Composable private fun NativeStatsScreen(store: NativeStore) {
    val tasks = store.tasks()
    val flights = store.flights()
    val completed = flights.filter { it.status == "Выполнено" }
    val totalMinutes = completed.sumOf { it.durationMinutes }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("СТАТИСТИКА", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric("ЗАДАЧИ", tasks.size.toString(), "${tasks.count { it.done }} выполнено", Modifier.weight(1f))
            Metric("ВЫЛЕТЫ", completed.size.toString(), "выполнено", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric("НАЛЁТ", "${totalMinutes / 60} ч ${totalMinutes % 60} мин", "по завершённым вылетам", Modifier.weight(1f))
            Metric("ДИСТАНЦИЯ", String.format(java.util.Locale.US, "%.1f км", completed.sumOf { it.distanceKm }), "по завершённым вылетам", Modifier.weight(1f))
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp)) {
                Text("Динамика", fontWeight = FontWeight.SemiBold)
                Text("Показатели рассчитываются из нативного журнала. По мере переноса других разделов сюда добавятся их метрики.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f))
            }
        }
    }
}


private data class RfResult(val distanceKm: Double, val fsplDb: Double, val receivedDbm: Double, val marginDb: Double, val horizonKm: Double)

private fun calculateRf(distanceKm: Double, frequencyMhz: Double, powerMw: Double, txGain: Double, rxGain: Double, sensitivityDbm: Double, lossesDb: Double, aircraftHeightM: Double, groundHeightM: Double): RfResult {
    val safeDistance = distanceKm.coerceAtLeast(0.01)
    val fspl = 32.44 + 20.0 * kotlin.math.log10(frequencyMhz) + 20.0 * kotlin.math.log10(safeDistance)
    val txDbm = 10.0 * kotlin.math.log10(powerMw)
    val received = txDbm + txGain + rxGain - lossesDb - fspl
    val horizon = 4.12 * (kotlin.math.sqrt(aircraftHeightM.coerceAtLeast(0.0)) + kotlin.math.sqrt(groundHeightM.coerceAtLeast(0.0)))
    return RfResult(distanceKm, fspl, received, received - sensitivityDbm, horizon)
}

@Composable private fun RfLabScreen() {
    var latA by remember { mutableStateOf("52.5200") }
    var lonA by remember { mutableStateOf("13.4050") }
    var latB by remember { mutableStateOf("52.5300") }
    var lonB by remember { mutableStateOf("13.4200") }
    var frequency by remember { mutableStateOf("5800") }
    var power by remember { mutableStateOf("1000") }
    var txGain by remember { mutableStateOf("2") }
    var rxGain by remember { mutableStateOf("8") }
    var sensitivity by remember { mutableStateOf("-90") }
    var losses by remember { mutableStateOf("2") }
    var aircraft by remember { mutableStateOf("100") }
    var ground by remember { mutableStateOf("5") }
    var marginRequired by remember { mutableStateOf("10") }
    var result by remember { mutableStateOf<RfResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    fun number(value: String) = value.replace(',', '.').toDoubleOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("РАДИОЛИНИЯ • LINK BUDGET", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text("Точки маршрута", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(latA, { latA = it }, Modifier.weight(1f), label = { Text("Широта A") }, singleLine = true)
            OutlinedTextField(lonA, { lonA = it }, Modifier.weight(1f), label = { Text("Долгота A") }, singleLine = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(latB, { latB = it }, Modifier.weight(1f), label = { Text("Широта B") }, singleLine = true)
            OutlinedTextField(lonB, { lonB = it }, Modifier.weight(1f), label = { Text("Долгота B") }, singleLine = true)
        }
        Text("Параметры радиолинии", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(frequency, { frequency = it }, Modifier.weight(1f), label = { Text("Частота, MHz") }, singleLine = true)
            OutlinedTextField(power, { power = it }, Modifier.weight(1f), label = { Text("Мощность, mW") }, singleLine = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(txGain, { txGain = it }, Modifier.weight(1f), label = { Text("Усиление TX, dBi") }, singleLine = true)
            OutlinedTextField(rxGain, { rxGain = it }, Modifier.weight(1f), label = { Text("Усиление RX, dBi") }, singleLine = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(sensitivity, { sensitivity = it }, Modifier.weight(1f), label = { Text("Чувствительность, dBm") }, singleLine = true)
            OutlinedTextField(losses, { losses = it }, Modifier.weight(1f), label = { Text("Потери, dB") }, singleLine = true)
        }
        Text("Высоты над землёй", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(aircraft, { aircraft = it }, Modifier.weight(1f), label = { Text("Аппарат, м") }, singleLine = true)
            OutlinedTextField(ground, { ground = it }, Modifier.weight(1f), label = { Text("Наземная, м") }, singleLine = true)
        }
        OutlinedTextField(marginRequired, { marginRequired = it }, label = { Text("Требуемый запас, dB") }, singleLine = true)
        Button(onClick = {
            val aLat = number(latA); val aLon = number(lonA); val bLat = number(latB); val bLon = number(lonB)
            val f = number(frequency); val p = number(power); val tg = number(txGain); val rg = number(rxGain)
            val s = number(sensitivity); val loss = number(losses); val ah = number(aircraft); val gh = number(ground); val req = number(marginRequired)
            if (listOf(aLat,aLon,bLat,bLon,f,p,tg,rg,s,loss,ah,gh,req).any { it == null } ||
                kotlin.math.abs(aLat!!) > 90 || kotlin.math.abs(bLat!!) > 90 || kotlin.math.abs(aLon!!) > 180 || kotlin.math.abs(bLon!!) > 180 ||
                f!! <= 0 || p!! <= 0 || loss!! < 0 || ah!! < 0 || gh!! < 0 || req!! < 0) {
                error = "Проверь координаты и параметры: частота/мощность должны быть положительными, потери и высоты — неотрицательными."
                result = null
            } else {
                val dLat = Math.toRadians(bLat!! - aLat!!)
                val dLon = Math.toRadians(bLon!! - aLon!!)
                val h = kotlin.math.sin(dLat/2).let { it*it } + kotlin.math.cos(Math.toRadians(aLat!!))*kotlin.math.cos(Math.toRadians(bLat!!))*kotlin.math.sin(dLon/2).let { it*it }
                val distance = 6371.0 * 2.0 * kotlin.math.asin(kotlin.math.sqrt(h.coerceIn(0.0,1.0)))
                result = calculateRf(distance, f!!, p!!, tg!!, rg!!, s!!, loss!!, ah!!, gh!!)
                error = null
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Рассчитать радиолинию") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        result?.let { r ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("РЕЗУЛЬТАТ РАСЧЁТА", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text("Дистанция: %.2f км".format(java.util.Locale.US, r.distanceKm))
                    Text("Потери в свободном пространстве: %.1f dB".format(java.util.Locale.US, r.fsplDb))
                    Text("Уровень на приёмнике: %.1f dBm".format(java.util.Locale.US, r.receivedDbm))
                    Text("Запас относительно чувствительности: %.1f dB".format(java.util.Locale.US, r.marginDb), fontWeight = FontWeight.Bold)
                    Text("Теоретический радиогоризонт: %.1f км".format(java.util.Locale.US, r.horizonKm))
                    val needed = number(marginRequired) ?: 10.0
                    Text(if (r.marginDb >= needed && r.distanceKm <= r.horizonKm) "Расчётный запас и радиогоризонт выдерживаются." else "Запас или радиогоризонт недостаточны.", color = if (r.marginDb >= needed && r.distanceKm <= r.horizonKm) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                }
            }
        }
        Text("Упрощённая оценка FSPL и радиогоризонта. Рельеф, здания, зона Френеля, помехи и каталоги антенн ещё не подключены; результат не гарантирует радиосвязь.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
    }
}


private data class WeatherReport(
    val place: String, val temperature: String, val feels: String, val description: String,
    val wind: String, val gust: String, val direction: String, val humidity: String,
    val pressure: String, val rain: String, val cloud: String, val visibility: String,
    val wind80: String, val wind120: String, val days: List<String>
)

private fun loadNativeWeather(query: String): WeatherReport {
    fun request(url: String): JSONObject {
        val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        connection.connectTimeout = 12000; connection.readTimeout = 15000
        return try {
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            val body = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (connection.responseCode !in 200..299) error("Сервис погоды ответил кодом ${connection.responseCode}")
            JSONObject(body)
        } finally { connection.disconnect() }
    }
    val parts = query.split(',').map { it.trim() }
    val lat: Double
    val lon: Double
    val place: String
    if (parts.size == 2 && parts.all { it.toDoubleOrNull() != null }) {
        lat = parts[0].toDouble(); lon = parts[1].toDouble()
        require(lat in -90.0..90.0 && lon in -180.0..180.0) { "Координаты вне допустимого диапазона." }
        place = query
    } else {
        val encoded = java.net.URLEncoder.encode(query, "UTF-8")
        val geo = request("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=5&language=ru&format=json")
        val result = geo.optJSONArray("results")?.optJSONObject(0) ?: error("Место не найдено. Введи название или координаты.")
        lat = result.getDouble("latitude"); lon = result.getDouble("longitude")
        place = listOf(result.optString("name"), result.optString("admin1"), result.optString("country")).filter { it.isNotBlank() }.joinToString(", ")
    }
    val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m&hourly=wind_speed_80m,wind_speed_120m,visibility&daily=weather_code,temperature_2m_max,temperature_2m_min,wind_speed_10m_max,wind_gusts_10m_max&wind_speed_unit=kmh&timezone=auto&forecast_days=7"
    val forecast = request(url)
    val current = forecast.optJSONObject("current") ?: error("В ответе нет текущей погоды.")
    val hourly = forecast.optJSONObject("hourly") ?: JSONObject()
    val daily = forecast.optJSONObject("daily") ?: JSONObject()
    val times = hourly.optJSONArray("time")
    var index = 0
    val now = current.optString("time")
    if (times != null) for (i in 0 until times.length()) if (times.optString(i) >= now) { index = i; break }
    fun hourlyValue(key: String): String {
        val value = hourly.optJSONArray(key)?.optDouble(index, Double.NaN) ?: Double.NaN
        return if (value.isFinite()) "%.1f".format(java.util.Locale.US, value) else "—"
    }
    val code = current.optInt("weather_code", -1)
    val description = when (code) {
        0 -> "Ясно"; 1,2 -> "Преимущественно ясно / переменная облачность"; 3 -> "Пасмурно"
        45,48 -> "Туман"; 51,53,55 -> "Морось"; 61,63,65 -> "Дождь"
        71,73,75 -> "Снег"; 80,81,82 -> "Ливни"; 95,96,99 -> "Гроза"; else -> "Условия по коду WMO $code"
    }
    val dayRows = mutableListOf<String>()
    val dates = daily.optJSONArray("time")
    val max = daily.optJSONArray("temperature_2m_max")
    val min = daily.optJSONArray("temperature_2m_min")
    val wind = daily.optJSONArray("wind_speed_10m_max")
    val gust = daily.optJSONArray("wind_gusts_10m_max")
    if (dates != null) for (i in 0 until dates.length()) {
        dayRows += "${dates.optString(i)} · ${max?.optDouble(i, Double.NaN)?.let { "%.0f".format(it) } ?: "—"}° / ${min?.optDouble(i, Double.NaN)?.let { "%.0f".format(it) } ?: "—"}° · ветер ${wind?.optDouble(i, Double.NaN)?.let { "%.0f".format(it) } ?: "—"} км/ч, порывы ${gust?.optDouble(i, Double.NaN)?.let { "%.0f".format(it) } ?: "—"}"
    }
    fun n(key: String, suffix: String = "") = current.optDouble(key, Double.NaN).let { if (it.isFinite()) "%.1f".format(java.util.Locale.US, it) + suffix else "—" }
    return WeatherReport(place, n("temperature_2m", "°C"), n("apparent_temperature", "°C"), description,
        n("wind_speed_10m", " км/ч"), n("wind_gusts_10m", " км/ч"), n("wind_direction_10m", "°"),
        n("relative_humidity_2m", "%"), n("pressure_msl", " hPa"), n("precipitation", " мм"),
        n("cloud_cover", "%"), hourlyValue("visibility").let { if (it == "—") it else "%.1f км".format(hourly.optJSONArray("visibility")!!.optDouble(index) / 1000.0) },
        hourlyValue("wind_speed_80m") + " км/ч", hourlyValue("wind_speed_120m") + " км/ч", dayRows)
}

@Composable private fun WeatherScreen() {
    var query by remember { mutableStateOf("Berlin") }
    var report by remember { mutableStateOf<WeatherReport?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("ПОГОДА ДЛЯ ПИЛОТА", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Город или широта, долгота") }, singleLine = true)
        Button(onClick = {
            loading = true; error = null
            Thread {
                try {
                    val value = loadNativeWeather(query.trim())
                    android.os.Handler(android.os.Looper.getMainLooper()).post { report = value; loading = false }
                } catch (e: Exception) {
                    android.os.Handler(android.os.Looper.getMainLooper()).post { error = e.message ?: "Не удалось получить прогноз."; loading = false }
                }
            }.start()
        }, enabled = !loading && query.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text(if (loading) "Загружаю прогноз…" else "Получить прогноз") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        report?.let { w ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(w.place, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(w.description, color = MaterialTheme.colorScheme.primary)
                    Text(w.temperature, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    Text("Ощущается как ${w.feels}")
                    Divider()
                    Text("Ветер: ${w.wind}, направление ${w.direction}, порывы ${w.gust}")
                    Text("Ветер на 80 м / 120 м: ${w.wind80} / ${w.wind120}")
                    Text("Влажность: ${w.humidity} • давление: ${w.pressure}")
                    Text("Облачность: ${w.cloud} • осадки: ${w.rain} • видимость: ${w.visibility}")
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("ПРОГНОЗ НА 7 ДНЕЙ", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    w.days.forEach { Text(it, fontSize = 12.sp) }
                }
            }
        }
        Text("Источник: Open-Meteo. Прогноз требует подключения к интернету. Это справочная информация, а не разрешение на полёт.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
    }
}


@Composable private fun NativeMapScreen() {
    val context = LocalContext.current
    var latitude by remember { mutableStateOf("52.5200") }
    var longitude by remember { mutableStateOf("13.4050") }
    var label by remember { mutableStateOf("Моя точка") }
    var error by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("КАРТА И ТОЧКИ", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(label, { label = it }, Modifier.fillMaxWidth(), label = { Text("Название точки") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(latitude, { latitude = it }, Modifier.weight(1f), label = { Text("Широта") }, singleLine = true)
            OutlinedTextField(longitude, { longitude = it }, Modifier.weight(1f), label = { Text("Долгота") }, singleLine = true)
        }
        Button(onClick = {
            val lat = latitude.replace(',', '.').toDoubleOrNull()
            val lon = longitude.replace(',', '.').toDoubleOrNull()
            if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
                error = "Координаты должны быть в диапазонах широта −90…90°, долгота −180…180°."
            } else {
                error = null
                val encoded = java.net.URLEncoder.encode(label.ifBlank { "Моя точка" }, "UTF-8")
                val geo = android.net.Uri.parse("geo:$lat,$lon?q=$lat,$lon($encoded)")
                try { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, geo)) }
                catch (_: Exception) {
                    val url = "https://www.openstreetmap.org/?mlat=$lat&mlon=$lon#map=14/$lat/$lon"
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                }
            }
        }, Modifier.fillMaxWidth()) { Text("Открыть точку на карте") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Точка для прогноза и радиолинии", fontWeight = FontWeight.SemiBold)
                Text("Эти координаты можно использовать в разделах «Погода» и RF LAB. Для просмотра карты откроется установленное картографическое приложение; если его нет, откроется OpenStreetMap.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f))
            }
        }
    }
}


@Composable private fun MediaScreen(store: NativeStore) {
    val context = LocalContext.current
    val files = remember { mutableStateListOf<NativeMedia>().apply { addAll(store.media()) } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            val name = try {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                } ?: uri.lastPathSegment ?: "Файл"
            } catch (_: Exception) { uri.lastPathSegment ?: "Файл" }
            val item = NativeMedia(System.currentTimeMillis(), name, uri.toString(), context.contentResolver.getType(uri) ?: "*/*")
            files.add(item); store.saveMedia(files)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("МЕДИАТЕКА", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("${files.size} файлов", fontSize = 13.sp)
            }
            Button(onClick = { picker.launch(arrayOf("image/*", "video/*", "audio/*", "application/pdf")) }) { Text("＋ Добавить") }
        }
        if (files.isEmpty()) Text("Добавь фото, видео, аудио или документы. Доступ к файлам сохраняется через системный выбор Android.")
        files.sortedByDescending { it.id }.forEach { file ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(file.name, fontWeight = FontWeight.SemiBold)
                        Text(file.mimeType, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
                    }
                    TextButton(onClick = {
                        try { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                            setDataAndType(android.net.Uri.parse(file.uri), file.mimeType); addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }) } catch (_: Exception) { }
                    }) { Text("Открыть") }
                    TextButton(onClick = { files.removeAll { it.id == file.id }; store.saveMedia(files) }) { Text("Удалить") }
                }
            }
        }
        Text("Файлы остаются в исходном хранилище Android и доступны приложению по сохранённому URI. Перенос содержимого старой IndexedDB и включение файлов в экспортную копию ещё не реализованы.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
    }
}


@Composable private fun AntennaStudioScreen() {
    var frequency by remember { mutableFloatStateOf(5800f) }
    var elements by remember { mutableFloatStateOf(7f) }
    var rotation by remember { mutableFloatStateOf(25f) }
    val wavelength = 299.792458 / frequency
    val drivenLength = wavelength / 2.0
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("3D-СТУДИЯ • YAGI", color = primaryColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text("Модель направленной антенны", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("3D-ПРОСМОТР • FILAMENT", color = primaryColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                SceneView(modifier = Modifier.fillMaxWidth().height(250.dp)) {
                    rememberModelInstance(modelLoader, "models/Box.glb")?.let { instance ->
                        ModelNode(modelInstance = instance, scaleToUnits = 1.0f, autoAnimate = true)
                    }
                }
                Text("Поверни модель одним пальцем, приблизь двумя. Это тестовая GLB-модель для проверки 3D-рендеринга.", fontSize = 11.sp, color = onSurfaceColor.copy(alpha = .65f))
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Canvas(Modifier.fillMaxWidth().height(230.dp).padding(10.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val angle = Math.toRadians(rotation.toDouble())
                val count = elements.toInt().coerceIn(3, 11)
                val spacing = size.width * .075f
                val half = (count - 1) / 2f
                val points = (0 until count).map { i ->
                    val x = (i - half) * spacing
                    val projectedX = cx + (x * kotlin.math.cos(angle)).toFloat()
                    val depth = x * kotlin.math.sin(angle)
                    val scale = (1.0 / (1.0 + depth / 500.0)).toFloat().coerceIn(.65f, 1.35f)
                    Triple(projectedX, scale, i)
                }
                val boomY = cy + 18f
                drawLine(onSurfaceColor.copy(alpha = .8f), Offset(points.first().first, boomY), Offset(points.last().first, boomY), 5.dp.toPx(), StrokeCap.Round)
                points.forEach { (x, scale, index) ->
                    val isDriven = index == count / 2
                    val length = (if (index == 0) drivenLength * 1.08 else if (isDriven) drivenLength else drivenLength * (1.0 - index * .018)) * 100f * scale
                    val halfLen = (length.toFloat() * size.height / 140f).coerceIn(12f, size.height * .42f)
                    val tint = if (isDriven) primaryColor else secondaryColor
                    drawLine(tint, Offset(x, boomY - halfLen), Offset(x, boomY + halfLen), if (isDriven) 4.dp.toPx() else 2.dp.toPx(), StrokeCap.Round)
                    drawCircle(tint, 3.dp.toPx(), Offset(x, boomY))
                }
                drawLine(primaryColor.copy(alpha = .45f), Offset(cx, 12f), Offset(cx, size.height - 12f), 1.dp.toPx())
            }
        }
        Text("Частота: ${frequency.toInt()} MHz")
        Slider(value = frequency, onValueChange = { frequency = it }, valueRange = 400f..12000f)
        Text("Количество элементов: ${elements.toInt()}")
        Slider(value = elements, onValueChange = { elements = it }, valueRange = 3f..11f, steps = 7)
        Text("Поворот модели: ${rotation.toInt()}°")
        Slider(value = rotation, onValueChange = { rotation = it }, valueRange = 0f..180f)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ГЕОМЕТРИЯ МОДЕЛИ", color = primaryColor, fontWeight = FontWeight.Bold)
                Text("Длина волны: %.1f мм".format(java.util.Locale.US, wavelength * 1000))
                Text("Ориентировочная длина активного элемента: %.1f мм".format(java.util.Locale.US, drivenLength * 1000))
                Text("Элементы: ${elements.toInt()} • расчётная частота: ${frequency.toInt()} MHz")
            }
        }
        Text("Это интерактивная параметрическая визуализация и первичная оценка размеров Yagi. Она не заменяет электромагнитное моделирование, диаграмму направленности и проверку согласования.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
    }
}


@Composable private fun GoshaScreen(store: NativeStore, onNavigate: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("gosha_settings", android.content.Context.MODE_PRIVATE) }
    var transcript by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("Привет! Я Гоша. Могу добавить задачу и подсказать сводку по журналу.") }
    var ttsReady by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var recognizing by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }
    var soundEnabled by remember { mutableStateOf(prefs.getBoolean("sound", true)) }
    var selectedVoice by remember { mutableStateOf(prefs.getString("voice", "") ?: "") }
    var voiceNames by remember { mutableStateOf(listOf<String>()) }
    var voiceMenu by remember { mutableStateOf(false) }
    var speechRate by remember { mutableFloatStateOf(prefs.getFloat("rate", 1.0f)) }
    var speechPitch by remember { mutableFloatStateOf(prefs.getFloat("pitch", 1.0f)) }
    val engine = remember {
        android.speech.tts.TextToSpeech(context) { status ->
            ttsReady = status == android.speech.tts.TextToSpeech.SUCCESS
        }
    }
    val recognizer = remember {
        if (android.speech.SpeechRecognizer.isRecognitionAvailable(context))
            android.speech.SpeechRecognizer.createSpeechRecognizer(context) else null
    }
    fun speak(text: String) {
        reply = text
        if (soundEnabled && ttsReady) {
            speaking = true
            engine.setSpeechRate(speechRate)
            engine.setPitch(speechPitch)
            engine.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "molniya-gosha")
        }
    }
    fun handleCommand(raw: String) {
        transcript = raw
        val command = raw.trim()
        val lower = command.lowercase(java.util.Locale("ru", "RU"))
        val createPrefixes = listOf("создай задачу", "добавь задачу", "запиши задачу", "поставь задачу")
        val prefix = createPrefixes.firstOrNull { lower.startsWith(it) }
        when {
            prefix != null -> {
                val title = command.drop(prefix.length).trim().trimStart(':', ',', '.', ' ')
                if (title.isBlank()) speak("Скажи название задачи после команды.")
                else {
                    val item = NativeTask(System.currentTimeMillis(), title, area = "general")
                    store.saveTasks(store.tasks() + item)
                    speak("Добавил задачу: $title")
                }
            }
            lower.contains("сколько") && lower.contains("задач") -> {
                val tasks = store.tasks()
                speak("Всего задач ${tasks.size}. Выполнено ${tasks.count { it.done }}. Осталось ${tasks.count { !it.done }}.")
            }
            lower.contains("сколько") && (lower.contains("вылет") || lower.contains("полёт") || lower.contains("полет")) -> {
                val flights = store.flights()
                val minutes = flights.filter { it.status == "Выполнено" }.sumOf { it.durationMinutes }
                speak("В журнале ${flights.size} вылетов. Общий налёт ${minutes / 60} часов ${minutes % 60} минут.")
            }
            lower.startsWith("открой ") || lower.startsWith("перейди в ") || lower.startsWith("покажи ") -> {
                val target = lower.removePrefix("открой ").removePrefix("перейди в ").removePrefix("покажи ").trim()
                val section = when {
                    target.contains("задач") -> "Задачи"
                    target.contains("вылет") || target.contains("полет") || target.contains("полёт") -> "Вылеты"
                    target.contains("погод") -> "Погода"
                    target.contains("карт") -> "Карта"
                    target.contains("статист") -> "Статистика"
                    target.contains("напомин") -> "Напоминания"
                    target.contains("оборуд") || target.contains("антенн") -> "Оборудование"
                    target.contains("журнал") -> "Журнал"
                    target.contains("rf") || target.contains("радио") -> "RF LAB"
                    target.contains("медиа") -> "Медиа"
                    target.contains("студи") -> "3D-студия"
                    target.contains("настрой") -> "Настройки"
                    target.contains("обзор") || target.contains("главн") -> "Обзор"
                    target.contains("меню") || target.contains("раздел") -> "Меню"
                    else -> ""
                }
                if (section.isNotBlank()) { speak("Открываю раздел " + section); onNavigate(section) } else speak("Не нашёл такой раздел.")
            }
            lower.contains("помощ") || lower == "что ты умеешь" -> speak("Я умею создавать задачи, считать задачи и вылеты, открывать разделы. Например: открой погоду или открой RF LAB.")
            lower.startsWith("добавь напоминание ") || lower.startsWith("создай напоминание ") ||
            lower.startsWith("запиши в журнал ") || lower.startsWith("добавь оборудование ") -> {
                val prefix = listOf("добавь напоминание ", "создай напоминание ", "запиши в журнал ", "добавь оборудование ").first { lower.startsWith(it) }
                val section = when { prefix.contains("напоминание") -> "Напоминания"; prefix.contains("оборудование") -> "Оборудование"; else -> "Журнал" }
                val title = command.drop(prefix.length).trim()
                if (title.isBlank()) speak("Назови запись после команды.")
                else {
                    val record = NativeRecord(System.currentTimeMillis(), title, "", java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale("ru")).format(java.util.Date()), false)
                    store.saveRecords(section, store.records(section) + record)
                    speak("Добавил запись в раздел " + section)
                }
            }
            lower.contains("сколько") && lower.contains("напомин") -> speak("В напоминаниях " + store.records("Напоминания").size + " записей.")
            lower.contains("сколько") && lower.contains("оборуд") -> speak("В оборудовании " + store.records("Оборудование").size + " записей.")
            lower.contains("сколько") && lower.contains("журнал") -> speak("В журнале " + store.records("Журнал").size + " записей.")
            lower == "стоп" || lower == "замолчи" || lower == "останови голос" -> { engine.stop(); speaking = false; speak("Хорошо, остановил озвучку.") }
            lower.contains("помощ") || lower == "что ты умеешь" -> speak("Я умею открывать разделы, создавать задачи, напоминания, записи в журнал и оборудование, считать задачи и вылеты. Скажи: открой погоду или добавь напоминание проверить аккумулятор.")
            lower.contains("привет") || lower.contains("здравствуй") -> speak("Привет! Чем помочь?")
            else -> speak("Не понял команду. Скажи «помощь», и я перечислю команды.")
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && recognizer != null) {
            val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(android.speech.RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            try { listening = true; recognizing = true; recognizer.startListening(intent) } catch (_: Exception) { listening = false; recognizing = false; speak("Не удалось запустить микрофон.") }
        } else if (!granted) speak("Для голосового ввода нужно разрешить доступ к микрофону.")
    }
    DisposableEffect(engine, recognizer) {
        recognizer?.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onReadyForSpeech(params: android.os.Bundle?) { listening = true; recognizing = false }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { listening = false }
            override fun onError(error: Int) { listening = false; recognizing = false; reply = "Не расслышал. Попробуй ещё раз." }
            override fun onResults(results: android.os.Bundle?) {
                listening = false
                recognizing = false
                val heard = results?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (heard.isNotBlank()) handleCommand(heard)
            }
            override fun onPartialResults(partialResults: android.os.Bundle?) {
                val partial = partialResults?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) transcript = partial
            }
            override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
        })
        onDispose {
            try { recognizer?.cancel(); recognizer?.destroy() } catch (_: Exception) {}
            try { engine.stop(); engine.shutdown() } catch (_: Exception) {}
        }
    }
    LaunchedEffect(ttsReady) {
        if (ttsReady) {
            engine.language = java.util.Locale("ru", "RU")
            val available = engine.voices?.filter { it.locale.language == "ru" }?.map { it.name }?.distinct().orEmpty()
            voiceNames = available
            if (selectedVoice.isNotBlank()) engine.voices?.firstOrNull { it.name == selectedVoice }?.let { engine.voice = it }
        }
    }
    DisposableEffect(engine) {
        engine.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { speaking = true }
            override fun onDone(utteranceId: String?) { speaking = false }
            override fun onError(utteranceId: String?) { speaking = false }
        })
        onDispose { }
    }
    var typed by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("ГОША • ГОЛОСОВОЙ ПОМОЩНИК", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){ TechIcon("gosha",Modifier.size(34.dp),MaterialTheme.colorScheme.primary); Text("Гоша", fontSize = 24.sp, fontWeight = FontWeight.Bold) }
                val spherePulse by rememberInfiniteTransition(label = "gosha-pulse").animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "pulse")
                Box(Modifier.size(92.dp).graphicsLayer { scaleX = if (listening || recognizing || speaking) spherePulse else 1f; scaleY = if (listening || recognizing || speaking) spherePulse else 1f }.background(Brush.radialGradient(listOf(Color(0xFFFFE7A3), Color(0xFF9A6810), Color(0xFF241806))), CircleShape), contentAlignment = Alignment.Center) {
                    TechIcon("gosha", Modifier.size(48.dp), Color(0xFFFFD66B))
                }
                Text(when { listening -> "СЛУШАЮ"; recognizing -> "РАСПОЗНАЮ"; speaking -> "ОТВЕЧАЮ"; else -> "ГОТОВ К РАБОТЕ" }, color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Text(reply)
                if (transcript.isNotBlank()) Text("Распознано: $transcript", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
                Button(onClick = { permission.launch(android.Manifest.permission.RECORD_AUDIO) }, enabled = recognizer != null && !listening && !recognizing, modifier = Modifier.fillMaxWidth()) {
                    Text(if (listening) "Слушаю…" else if (recognizer == null) "Распознавание речи недоступно" else "Сказать команду")
                }
                OutlinedTextField(typed, { typed = it }, Modifier.fillMaxWidth(), label = { Text("Или введи команду") })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = typed.isNotBlank(), onClick = { handleCommand(typed); typed = "" }, modifier = Modifier.weight(1f)) { Text("Отправить") }
                    OutlinedButton(onClick = { speak(reply) }, enabled = ttsReady, modifier = Modifier.weight(1f)) { Text("Повторить голосом") }
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("НАСТРОЙКИ ГОШИ", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Голосовые ответы", Modifier.weight(1f))
                    Switch(checked = soundEnabled, onCheckedChange = { soundEnabled = it; prefs.edit().putBoolean("sound", it).apply() })
                }
                OutlinedButton(onClick = { voiceMenu = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (selectedVoice.isBlank()) "Выбрать русский голос" else "Голос: " + selectedVoice.take(32))
                }
                DropdownMenu(expanded = voiceMenu, onDismissRequest = { voiceMenu = false }) {
                    voiceNames.forEach { name ->
                        DropdownMenuItem(text = { Text(name) }, onClick = {
                            selectedVoice = name
                            prefs.edit().putString("voice", name).apply()
                            engine.voices?.firstOrNull { it.name == name }?.let { engine.voice = it }
                            voiceMenu = false
                            speak("Голос изменён.")
                        })
                    }
                    if (voiceNames.isEmpty()) DropdownMenuItem(text = { Text("Русские голоса не найдены в Android") }, onClick = { voiceMenu = false })
                }
                Text("Скорость речи: " + String.format(java.util.Locale.US, "%.1f×", speechRate), fontSize = 12.sp)
                Slider(value = speechRate, onValueChange = { speechRate = it; prefs.edit().putFloat("rate", it).apply() }, valueRange = 0.75f..1.35f)
                Text("Высота голоса: " + String.format(java.util.Locale.US, "%.1f", speechPitch), fontSize = 12.sp)
                Slider(value = speechPitch, onValueChange = { speechPitch = it; prefs.edit().putFloat("pitch", it).apply() }, valueRange = 0.75f..1.3f)
                TextButton(onClick = { try { context.startActivity(android.content.Intent("com.android.settings.TTS_SETTINGS")) } catch (_: Exception) { speak("Открой настройки телефона и найди Синтез речи.") } }) { Text("Настроить или установить голоса Android") }
                Text("Доступные мужские и женские варианты определяются речевыми пакетами, установленными на телефоне. Выбор сохраняется.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
            }
        }
        Text("Команды: «Открой задачи», «Открой RF LAB», «Создай задачу проверить антенну», «Добавь напоминание зарядить аккумулятор», «Запиши в журнал обслуживание», «Сколько вылетов?», «Помощь». Гоша работает, пока приложение открыто.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
    }
}
