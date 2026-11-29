package com.base.sms

import java.io.BufferedWriter
import java.nio.file.Files
import java.nio.file.Path
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLStreamConstants
import javax.xml.stream.XMLStreamException
import kotlin.system.exitProcess

fun main(args: Array<String>) {
  require(args.size == 2) { "Usage: MainKt <sms-backup.xml> <output.csv>" }
  val input = Path.of(args[0])
  val output = Path.of(args[1]).toAbsolutePath()
  require(!Files.exists(output)) { "The output file already exists." }
  val temporary = Files.createTempFile(output.parent, ".sms-classifier-", ".tmp")
  val exitCode = try {
    val factory = XMLInputFactory.newFactory()
    factory.setProperty(XMLInputFactory.SUPPORT_DTD, false)
    factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false)
    var total = 0
    var expenses = 0
    Files.newInputStream(input).buffered().use { stream ->
      val reader = factory.createXMLStreamReader(stream)
      try {
        check(reader.nextTag() == XMLStreamConstants.START_ELEMENT && reader.localName == "smses") {
          "Expected an SMS backup with an smses root element."
        }
        Files.newBufferedWriter(temporary).use { writer ->
          writer.write("sms,category,expense_amount_rial\r\n")
          while (reader.hasNext()) {
            if (reader.next() != XMLStreamConstants.START_ELEMENT || reader.localName != "sms") {
              continue
            }
            val body = reader.getAttributeValue(null, "body").orEmpty()
            val expense = SmsExpenseParser.parse(body)
            writer.writeSms(body, expense)
            total++
            if (expense != null) expenses++
          }
        }
      } finally {
        reader.close()
      }
    }
    Files.move(temporary, output)
    println("Wrote $total SMS rows ($expenses expense, ${total - expenses} non-expense).")
    0
  } catch (error: XMLStreamException) {
    // XML diagnostics can include message text. Report only the location.
    val location = error.location
    System.err.println("Invalid XML at line ${location?.lineNumber}, column ${location?.columnNumber}.")
    1
  } finally {
    Files.deleteIfExists(temporary)
  }
  if (exitCode != 0) exitProcess(exitCode)
}

private fun BufferedWriter.writeSms(body: String, expense: ParsedSmsExpense?) {
  write("\"")
  write(body.replace("\"", "\"\""))
  write("\",")
  if (expense == null) {
    write("not_expense,")
  } else {
    write("expense,")
    write(expense.amount.toString())
  }
  write("\r\n")
}
