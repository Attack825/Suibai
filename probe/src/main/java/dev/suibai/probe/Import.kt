package dev.suibai.probe

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.xmlpull.v1.XmlPullParser
import java.util.zip.ZipInputStream
import java.nio.ByteBuffer

private fun java.io.InputStream.limited(max:Int):ByteArray {
    val out=java.io.ByteArrayOutputStream()
    val block=ByteArray(8192)
    while(true){
        val n=read(block)
        if(n<0)break
        require(out.size()+n<=max){"文件过大，请拆分后导入"}
        out.write(block,0,n)
    }
    return out.toByteArray()
}
private fun word(data:ByteArray):String {
    ZipInputStream(data.inputStream()).use { z->
        while(true){
            val e=z.nextEntry?:break
            if(e.name!="word/document.xml")continue
            val xml=Xml.newPullParser()
            xml.setInput(z.limited(8*1024*1024).inputStream(),null)
            return buildString{
                while(xml.next()!=XmlPullParser.END_DOCUMENT){
                    if(xml.eventType==XmlPullParser.START_TAG)when(xml.name){
                        "t"->append(xml.nextText())
                        "br","cr"->append('\n')
                        "tab"->append('\t')
                    }
                    if(xml.eventType==XmlPullParser.END_TAG&&xml.name=="p")append('\n')
                }
            }
        }
    }
    error("无效的 DOCX")
}
internal fun importScript(ctx:Context,u:Uri):Script{
    val cr=ctx.contentResolver
    val name=cr.query(u,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{
        if(it.moveToFirst())it.getString(0) else null
    }?:"导入文稿"
    val data=cr.openInputStream(u)!!.use{it.limited(16*1024*1024)}
    val text=when(name.substringAfterLast('.').lowercase()){
        "docx"->word(data)
        "pdf"->{
            PDFBoxResourceLoader.init(ctx.applicationContext)
            PDDocument.load(data).use{
                require(it.numberOfPages<=120){"请将 PDF 拆分为 120 页以内"}
                PDFTextStripper().getText(it)
            }
        }
        "txt","md"->{
            val encoding=when(data.take(2)){
                listOf((-2).toByte(),(-1).toByte()),listOf((-1).toByte(),(-2).toByte())->Charsets.UTF_16
                else->Charsets.UTF_8
            }
            runCatching{encoding.newDecoder().decode(ByteBuffer.wrap(data)).toString()}
                .getOrElse{charset("GB18030").newDecoder().decode(ByteBuffer.wrap(data)).toString()}
        }
        else->throw IllegalArgumentException("请使用 TXT、DOCX 或文字版 PDF，旧版 Word 请先另存为 DOCX")
    }.removePrefix("\uFEFF").replace("\r\n","\n").trim()
    require(text.isNotBlank()&&'\u0000' !in text){"未读到正文，扫描件请先转为文字"}
    require(text.length<=60000){"超过 6 万字符，请分段导入"}
    return Script(title=name.substringBeforeLast('.').take(40),body=text)
}
