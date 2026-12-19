package ru.molniya.app

import android.content.Intent
import android.os.Bundle
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class Section(val name:String,val detail:String,val glyph:String)
private val sections=listOf(
 Section("Задачи","Планы и чек-листы","✓"),Section("Вылеты","Полёты и маршруты","✈"),
 Section("Погода","Условия и прогноз","☼"),Section("Карта","Точки и ориентиры","⌖"),
 Section("Статистика","Сводки и динамика","▥"),Section("Напоминания","События и уведомления","◷"),
 Section("Оборудование","Состояние и обслуживание","⌁"),Section("Журнал","История работ","▤"),
 Section("RF LAB","Радиочастоты и расчёты","〰"),Section("Медиа","Фото и файлы","▧"),
 Section("3D-студия","Модели и визуализация","◇"),Section("Гоша","Голосовой помощник","◉")
)
class MainActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState)
  var importStatus by mutableStateOf<String?>(null)
  val importPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
   if (uri != null) {
    try {
     val input = contentResolver.openInputStream(uri) ?: error("Не удалось открыть выбранный файл.")
     val report = BackupArchiveValidator.validate(BackupArchiveValidator.readBounded(input))
     importStatus = if (report.valid) report.message + "\\nЗаписей localStorage: ${report.localStorageEntries}\\nБаз IndexedDB: ${report.databases}\\nХранилищ: ${report.objectStores}\\nЗаписей: ${report.records}\\nМедиафайлов: ${report.mediaFiles} (${report.mediaBytes / 1024} КБ)" else "Проверка не пройдена: ${report.message}"
    } catch (e: Exception) { importStatus = "Не удалось проверить архив: ${e.message ?: "ошибка чтения"}" }
   }
  }
  setContent{
   val colors=darkColorScheme(primary=androidx.compose.ui.graphics.Color(0xFF61E6D2),secondary=androidx.compose.ui.graphics.Color(0xFF91A9FF),background=androidx.compose.ui.graphics.Color(0xFF080D18),surface=androidx.compose.ui.graphics.Color(0xFF111A2A),surfaceVariant=androidx.compose.ui.graphics.Color(0xFF1B2940))
   MaterialTheme(colorScheme=colors){ Dashboard(
    onLegacy={startActivity(Intent(this,LegacyActivity::class.java))},
    onBackup={startActivity(Intent(this,LegacyActivity::class.java).putExtra("create_backup",true))},
    onImport={importPicker.launch(arrayOf("application/json","*/*"))}, importStatus=importStatus
   )}
  }
 }
}
@Composable private fun Dashboard(onLegacy:()->Unit,onBackup:()->Unit,onImport:()->Unit,importStatus:String?){
 var selected by remember{mutableStateOf("Обзор")}
 val nav=listOf("Обзор","Задачи","Вылеты","Гоша")
 Scaffold(containerColor=MaterialTheme.colorScheme.background,bottomBar={
  NavigationBar(containerColor=MaterialTheme.colorScheme.surface){nav.forEach{n->
   NavigationBarItem(selected==n,{selected=n},icon={Text(when(n){"Обзор"->"⌂";"Задачи"->"✓";"Вылеты"->"✈";else->"◉"},fontSize=19.sp)},label={Text(n,fontSize=10.sp)})
  }}
 }){ pad->
  LazyColumn(Modifier.fillMaxSize().padding(pad),contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
   item{
    Row(verticalAlignment=Alignment.CenterVertically){
     Column(Modifier.weight(1f)){Text("МОЛНИЯ / CONTROL",color=MaterialTheme.colorScheme.primary,fontSize=11.sp,fontWeight=FontWeight.Bold,letterSpacing=2.sp)
      Text(if(selected=="Обзор")"Центр управления" else selected,fontSize=27.sp,fontWeight=FontWeight.Bold)
      Text("Новая нативная платформа",color=MaterialTheme.colorScheme.onSurface.copy(alpha=.6f),fontSize=13.sp)}
     Box(Modifier.size(46.dp).background(MaterialTheme.colorScheme.surfaceVariant,CircleShape),contentAlignment=Alignment.Center){Text("⚡",fontSize=25.sp)}
    }
   }
   item{Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)){
    (listOf("Обзор") + sections.map{it.name}).forEach{FilterChip(selected==it,{selected=it},label={Text(it)})}
   }}
   if(selected=="Обзор"){
    item{Card(shape=RoundedCornerShape(24.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
     Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceVariant,MaterialTheme.colorScheme.surface))).padding(18.dp)){
      Column{Text("НОВАЯ ВЕРСИЯ • PREVIEW",color=MaterialTheme.colorScheme.primary,fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=1.4.sp)
       Spacer(Modifier.height(8.dp));Text("Всё важное — на одном экране",fontSize=21.sp,fontWeight=FontWeight.Bold)
       Text("Новая оболочка на Compose. Прежние инструменты доступны, пока переносим функции и данные.",fontSize=13.sp,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.7f))
       Spacer(Modifier.height(15.dp));Button(onClick=onLegacy,Modifier.fillMaxWidth()){Text("Открыть рабочую Молнию  →")}
      }
     }
    }}
    item{Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
     Metric("ЗАДАЧИ","—","нет импорта",Modifier.weight(1f));Metric("ВЫЛЕТЫ","—","нет импорта",Modifier.weight(1f));Metric("СИСТЕМА","NEW","Compose",Modifier.weight(1f))
    }}
    item{Card(shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
     Column(Modifier.padding(16.dp)){Text("АКТИВНОСТЬ",color=MaterialTheme.colorScheme.primary,fontSize=11.sp,fontWeight=FontWeight.Bold,letterSpacing=1.5.sp)
      Text("Визуальная аналитика",fontSize=19.sp,fontWeight=FontWeight.SemiBold);Spacer(Modifier.height(12.dp));Graph()
      Text("Демо-график. Реальные показатели подключим после переноса хранилища.",fontSize=11.sp,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.55f))
     }
    }}
    item{Text("ВСЕ РАЗДЕЛЫ",color=MaterialTheme.colorScheme.primary,fontSize=11.sp,fontWeight=FontWeight.Bold,letterSpacing=1.5.sp)}
    items(sections.chunked(2)){pair->Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
     pair.forEach{SectionTile(it,Modifier.weight(1f)){selected=it.name}}
     if(pair.size==1)Spacer(Modifier.weight(1f))
    }}
    item{OutlinedButton(onClick=onBackup,Modifier.fillMaxWidth()){Text("⇩  Создать резервную копию данных")}}
    item{OutlinedButton(onClick=onImport,Modifier.fillMaxWidth()){Text("Проверить архив резервной копии")}}
    if(importStatus!=null)item{Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant)){Text(importStatus,Modifier.padding(14.dp),fontSize=12.sp)}}
   }else{
    val section=sections.firstOrNull{it.name==selected}
    item{Card(shape=RoundedCornerShape(24.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
     Column(Modifier.padding(20.dp)){Text(section?.glyph?:"⚡",fontSize=38.sp,color=MaterialTheme.colorScheme.primary)
      Text(section?.name?:selected,fontSize=24.sp,fontWeight=FontWeight.Bold);Text(section?.detail?:"Главная панель",color=MaterialTheme.colorScheme.onSurface.copy(alpha=.6f))
      Spacer(Modifier.height(14.dp));Text("Экран новой версии подготовлен. Подключение прежней логики и данных выполняется поэтапно, чтобы сохранить пользовательскую информацию.")
      Spacer(Modifier.height(16.dp));OutlinedButton(onClick={},Modifier.fillMaxWidth(),enabled=false){Text("Нативный перенос этого раздела выполняется")}
     }
    }}
    item{Card(shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
     Column(Modifier.padding(16.dp)){Text("ВИЗУАЛЬНАЯ ПАНЕЛЬ",color=MaterialTheme.colorScheme.primary,fontSize=11.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(12.dp));Graph()
      Text("Пока демонстрация — реальные данные появятся после интеграции.",fontSize=11.sp,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.55f))}
    }}
    item{OutlinedButton(onClick=onBackup,Modifier.fillMaxWidth()){Text("Создать резервную копию данных")}}
    item{OutlinedButton(onClick=onImport,Modifier.fillMaxWidth()){Text("Проверить архив резервной копии")}}
    if(importStatus!=null)item{Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant)){Text(importStatus,Modifier.padding(14.dp),fontSize=12.sp)}}
   }
   item{Text("MOLNIYA • TEST BUILD",Modifier.fillMaxWidth(),textAlign=TextAlign.Center,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.35f),fontSize=10.sp,letterSpacing=1.5.sp)}
  }
 }
}
@Composable private fun Metric(title:String,value:String,sub:String,modifier:Modifier){
 Card(modifier,shape=RoundedCornerShape(17.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
  Column(Modifier.padding(11.dp)){Text(title,color=MaterialTheme.colorScheme.primary,fontSize=9.sp,fontWeight=FontWeight.Bold);Text(value,fontSize=21.sp,fontWeight=FontWeight.Bold);Text(sub,fontSize=9.sp,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.55f))}
 }
}
@Composable private fun SectionTile(section:Section,modifier:Modifier,onClick:()->Unit){
 Card(modifier.clickable{onClick()},shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
  Column(Modifier.fillMaxWidth().padding(13.dp)){Box(Modifier.size(38.dp).background(MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){Text(section.glyph,fontSize=21.sp,color=MaterialTheme.colorScheme.primary)}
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
