package dev.sourav.qrforge
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import javax.xml.parsers.DocumentBuilderFactory

class StudioTest {
    @Test fun cardEscapesFields(){
        val value=businessCard("A","123456","a@b.com","Team\nTEL:12345","Dev","example.org")
        assertTrue(value.contains("ORG:Team TEL:12345"))
        assertTrue(value.contains("URL:https://example.org"))
        assertEquals(1,value.lines().count{it.startsWith("TEL:")})
    }
    @Test fun transferShuffled(){
        val bytes=ByteArray(8192){it.toByte()}
        val frames=packets(bytes)
        val r=Receiver()
        assertNull(r.accept(frames.last()))
        assertArrayEquals(bytes,frames.reversed().map{r.accept(it)}.last())
    }
    @Test fun transferRejectsCorruption(){
        val changed=packets("hello".toByteArray()).single().replace("aGVs","YmFk")
        assertTrue(runCatching{Receiver().accept(changed)}.isFailure)
        assertTrue(runCatching{packets(ByteArray(8193))}.isFailure)
    }
    @Test fun passwordRoundtrip(){
        val phrase="a strong long test phrase"
        val encoded=seal("नमस्ते",phrase)
        assertEquals("नमस्ते",unseal(encoded,phrase))
        assertTrue(runCatching{unseal(encoded,"different password")}.isFailure)
    }
    @Test fun vectorXml(){
        val out=ByteArrayOutputStream()
        svg("A&B",0xff005544.toInt(),out)
        val doc=DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(out.toByteArray().inputStream())
        assertEquals("svg",doc.documentElement.tagName)
        assertEquals(1,doc.getElementsByTagName("path").length)
    }
}
