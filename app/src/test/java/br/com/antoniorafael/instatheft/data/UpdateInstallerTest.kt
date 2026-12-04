package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateInstallerTest {

    @Test fun `le o hash do arquivo sha256 publicado`() {
        val hash = "9efbb7f9c79845235ac72ab9d542f019d950eaece4b652d1700f3772d344aee3"
        assertEquals(hash, UpdateInstaller.parseSha256("$hash  Instatheft-v1.4.0.apk\n"))
        assertEquals(hash, UpdateInstaller.parseSha256(hash.uppercase()))
        assertNull(UpdateInstaller.parseSha256("nao-e-hash Instatheft.apk"))
        assertNull(UpdateInstaller.parseSha256(""))
    }

    @Test fun `calcula sha256`() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            UpdateInstaller.sha256Hex(ByteArray(0)),
        )
    }
}
