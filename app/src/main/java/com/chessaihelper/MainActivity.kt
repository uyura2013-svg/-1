package com.chessaihelper
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  window.statusBarColor = android.graphics.Color.rgb(13,17,23)
  window.navigationBarColor = android.graphics.Color.rgb(13,17,23)
  setContent { ChessScreen(applicationInfo.nativeLibraryDir) }
 }
}
private const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
private val glyphs = mapOf('k' to "♚",'q' to "♛",'r' to "♜",'b' to "♝",'n' to "♞",'p' to "♟",'K' to "♔",'Q' to "♕",'R' to "♖",'B' to "♗",'N' to "♘",'P' to "♙")
@Composable private fun ChessScreen(nativeDir: String) {
 var fen by remember { mutableStateOf(START_FEN) }
 var result by remember { mutableStateOf("Загрузи позицию через FEN и нажми АНАЛИЗ.") }
 var busy by remember { mutableStateOf(false) }
 var depth by remember { mutableStateOf("18") }
 val board = remember(fen) { decodeFen(fen) }
 val bg = Color(0xFF0D1117); val panel = Color(0xFF161B22)
 MaterialTheme(colorScheme = darkColorScheme(background=bg, surface=panel, primary=Color(0xFF55C2A3))) {
  Column(Modifier.fillMaxSize().background(bg).padding(16.dp)) {
   Text("CHESS ANALYZER", color=Color.White, fontSize=24.sp, fontWeight=FontWeight.Black)
   Text("LOCAL STOCKFISH ENGINE", color=Color(0xFF55C2A3), fontSize=11.sp)
   Spacer(Modifier.height(16.dp))
   Column(Modifier.fillMaxWidth().aspectRatio(1f).border(2.dp,Color.DarkGray)) {
    for (r in 0..7) Row(Modifier.weight(1f)) {
     for (c in 0..7) Box(Modifier.weight(1f).fillMaxHeight().background(if ((r+c)%2==0) Color(0xFFE6DCC8) else Color(0xFF779477)), contentAlignment=Alignment.Center) {
      val p=board[r*8+c]; if (p!=' ') Text(glyphs[p] ?: "", fontSize=30.sp, color=if(p.isUpperCase()) Color.White else Color(0xFF20252B))
     }
    }
   }
   Spacer(Modifier.height(14.dp)); Text("FEN позиции",color=Color.LightGray,fontSize=12.sp)
   BasicTextField(fen,{fen=it},Modifier.fillMaxWidth().background(panel,RoundedCornerShape(8.dp)).padding(12.dp),textStyle=androidx.compose.ui.text.TextStyle(color=Color.White,fontSize=12.sp))
   Spacer(Modifier.height(10.dp))
   Row(verticalAlignment=Alignment.CenterVertically) {
    Text("Глубина",color=Color.LightGray); Spacer(Modifier.width(8.dp))
    listOf("12","18","24").forEach { d -> FilterChip(selected=depth==d,onClick={depth=d},label={Text(d)}) }
    Spacer(Modifier.weight(1f))
    Button(onClick={if(!busy) busy=true},enabled=!busy){Text(if(busy) "АНАЛИЗ…" else "АНАЛИЗ")}
   }
   LaunchedEffect(busy) { if(busy) { result=withContext(Dispatchers.IO){ analyze(nativeDir,fen,depth.toIntOrNull() ?: 18) }; busy=false } }
   Spacer(Modifier.height(12.dp)); Text("АНАЛИЗ ПОЗИЦИИ",color=Color(0xFF55C2A3),fontWeight=FontWeight.Bold)
   LazyColumn(Modifier.fillMaxWidth().weight(1f).background(panel,RoundedCornerShape(10.dp)).padding(14.dp)){ item { Text(result,color=Color.White,fontSize=14.sp,lineHeight=21.sp) } }
   Text("Офлайн-анализ своих партий и позиций",color=Color.Gray,fontSize=10.sp)
  }
 }
}
private fun decodeFen(fen:String):List<Char>{
 val a=MutableList(64){' '}; val rows=fen.trim().substringBefore(' ').split('/'); if(rows.size!=8)return a
 rows.forEachIndexed{r,row->var c=0; row.forEach{ch->if(ch.isDigit())c+=ch.digitToInt() else if(c<8)a[r*8+c++]=ch}}; return a
}
private fun analyze(dir:String,fen:String,depth:Int):String=try{
 val exe=java.io.File(dir,"libstockfish.so"); if(!exe.exists()) return "Stockfish не найден в APK."
 val p=ProcessBuilder(exe.absolutePath).redirectErrorStream(true).start(); val w=OutputStreamWriter(p.outputStream); val rd=BufferedReader(InputStreamReader(p.inputStream))
 fun cmd(s:String){w.write(s+"\n");w.flush()}
 cmd("uci"); var line:String?; while(true){line=rd.readLine()?:break;if(line.startsWith("uciok"))break}
 cmd("isready"); while(true){line=rd.readLine()?:break;if(line.startsWith("readyok"))break}
 cmd("setoption name Threads value 2"); cmd("setoption name MultiPV value 3"); cmd("position fen "+fen); cmd("go depth "+depth)
 val out=StringBuilder(); var count=0
 while(true){line=rd.readLine()?:break; if(line.startsWith("info") && line.contains(" pv ") && count<3){
  val score=Regex("score (cp|mate) (-?\\d+)").find(line); val pv=line.substringAfter(" pv ");
  val label=if(score==null) "Вариант" else if(score.groupValues[1]=="mate") "Мат "+score.groupValues[2] else "Оценка "+(score.groupValues[2].toInt()/100.0)
  out.append(label+"  •  "+pv+"\n");count++
 }; if(line.startsWith("bestmove")){out.append("\nЛучший ход: "+line.substringAfter("bestmove ").substringBefore(" "));break} }
 cmd("quit"); p.destroy(); if(out.isEmpty()) "Движок не вернул вариант." else out.toString()
}catch(e:Exception){"Ошибка Stockfish: "+e.message}