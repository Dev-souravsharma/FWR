package dev.sourav.qrforge

import org.junit.Assert.*
import org.junit.Test
import javax.xml.parsers.DocumentBuilderFactory

class ArtworkTest {
    @Test fun everyShapePairIsValidXml(){
        val parser=DocumentBuilderFactory.newInstance().newDocumentBuilder()
        for(i in patterns.indices)for(j in eyes.indices){
            val svg=artwork("https://example.org",Style(pattern=i,eye=j))
            val root=parser.parse(svg.byteInputStream()).documentElement
            assertEquals("svg",root.tagName)
            assertEquals("2048",root.getAttribute("width"))
        }
    }
    @Test fun allPresetsSupportUpi(){
        val text=payload("UPI","sample@bank","Sample Store","12.50")
        presets.values.forEach { assertTrue(artwork(text,it).contains("<path")) }
    }
    @Test fun checksBothGradientEnds(){
        assertTrue(runCatching{artwork("test",Style(blend=true,end="FaFaFa"))}.isFailure)
        assertTrue(runCatching{artwork("test",Style(ink="EEEEEE"))}.isFailure)
    }
    @Test fun rejectsUnsafeOrMalformedStyles(){
        assertTrue(runCatching{artwork("test",Style(ink="bad"))}.isFailure)
        assertTrue(runCatching{artwork("test",Style(),"x\"/>")}.isFailure)
    }
    @Test fun contentIsEncodedOnly(){
        val value="<script>alert('hello')</script>"
        assertFalse(artwork(value,Style()).contains(value))
    }
    @Test fun emptyAndOversizeAreRejected(){
        for(text in listOf("","x".repeat(1201)))assertTrue(runCatching{artwork(text,Style())}.isFailure)
    }
}
