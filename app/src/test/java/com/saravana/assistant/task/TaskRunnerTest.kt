package com.saravana.assistant.task

import com.saravana.assistant.contacts.Contact
import com.saravana.assistant.contacts.FakeContactRepository
import com.saravana.assistant.contacts.PhoneNumber
import com.saravana.assistant.tools.Dialer
import com.saravana.assistant.tools.FindContactTool
import com.saravana.assistant.tools.PlaceCallTool
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TaskRunnerTest {

    private class FakeDialer : Dialer {
        val dialedNumbers = mutableListOf<String>()
        override fun dial(phoneNumber: String) {
            dialedNumbers.add(phoneNumber)
        }
    }

    private lateinit var dialer: FakeDialer
    private lateinit var runner: TaskRunner

    @Before
    fun setUp() {
        val repository = FakeContactRepository()
        dialer = FakeDialer()
        runner = TaskRunner(
            findContactTool = FindContactTool(repository),
            placeCallTool = PlaceCallTool(repository, dialer)
        )
    }

    @Test
    fun `call brother asks question and 2 picks Karthik and dials`() = runBlocking {
        val askMessages = runner.handle("call brother")
        assertEquals(listOf("Which one: Arun (Brother) or Karthik Anna?"), askMessages)
        assertTrue(runner.state is TaskState.WaitingForAnswer)
        assertTrue(dialer.dialedNumbers.isEmpty())

        val doneMessages = runner.handle("2")
        assertEquals(listOf("Opening dialer for Karthik Anna (+91 98765 11111)."), doneMessages)
        assertEquals(listOf("+91 98765 11111"), dialer.dialedNumbers)
        assertEquals(TaskState.Idle, runner.state)
    }

    @Test
    fun `unclear reply banana asks question again and keeps waiting`() = runBlocking {
        val question = "Which one: Arun (Brother) or Karthik Anna?"
        assertEquals(listOf(question), runner.handle("call brother"))

        val retryMessages = runner.handle("banana")
        assertEquals(listOf(question), retryMessages)
        assertTrue(runner.state is TaskState.WaitingForAnswer)
        assertTrue(dialer.dialedNumbers.isEmpty())

        val resolvedMessages = runner.handle("Arun")
        assertEquals(listOf("Opening dialer for Arun (Brother) (+91 98765 43210)."), resolvedMessages)
        assertEquals(listOf("+91 98765 43210"), dialer.dialedNumbers)
        assertEquals(TaskState.Idle, runner.state)
    }

    @Test
    fun `cancel returns to Idle without dialing`() = runBlocking {
        runner.handle("call brother")
        assertTrue(runner.state is TaskState.WaitingForAnswer)

        val cancelMessages = runner.handle("cancel")
        assertEquals(listOf("Okay, cancelled."), cancelMessages)
        assertTrue(dialer.dialedNumbers.isEmpty())
        assertEquals(TaskState.Idle, runner.state)
    }

    @Test
    fun `call zzz returns NotFound question and stays Idle`() = runBlocking {
        val messages = runner.handle("call zzz")
        assertEquals(listOf("I can't find zzz. Who should I call?"), messages)
        assertTrue(dialer.dialedNumbers.isEmpty())
        assertEquals(TaskState.Idle, runner.state)
    }

    @Test
    fun `unambiguous call runs PlaceCallTool immediately`() = runBlocking {
        val messages = runner.handle("call Karthik Anna")
        assertEquals(listOf("Opening dialer for Karthik Anna (+91 98765 11111)."), messages)
        assertEquals(listOf("+91 98765 11111"), dialer.dialedNumbers)
        assertEquals(TaskState.Idle, runner.state)
    }

    @Test
    fun `contact with multiple numbers asks which number and dials selected`() = runBlocking {
        val contacts = listOf(
            Contact(
                id = 5L,
                name = "Priya",
                phoneNumbers = listOf(
                    PhoneNumber(501L, "+91 90000 11111", "Mobile"),
                    PhoneNumber(502L, "+91 90000 22222", "Work")
                )
            )
        )
        val repo = FakeContactRepository(contacts = contacts, aliases = emptyMap())
        val multiRunner = TaskRunner(FindContactTool(repo), PlaceCallTool(repo, dialer))

        val askMessages = multiRunner.handle("call Priya")
        assertEquals(
            listOf("Which number: +91 90000 11111 (Mobile) or +91 90000 22222 (Work)?"),
            askMessages
        )
        assertTrue(multiRunner.state is TaskState.WaitingForAnswer)
        assertTrue(dialer.dialedNumbers.isEmpty())

        val doneMessages = multiRunner.handle("Work")
        assertEquals(listOf("Opening dialer for Priya (+91 90000 22222)."), doneMessages)
        assertEquals(listOf("+91 90000 22222"), dialer.dialedNumbers)
        assertEquals(TaskState.Idle, multiRunner.state)
    }

    @Test
    fun `contact with no phone number reports clear message and returns Idle`() = runBlocking {
        val contacts = listOf(Contact(id = 6L, name = "Sam", phoneNumbers = emptyList()))
        val repo = FakeContactRepository(contacts = contacts, aliases = emptyMap())
        val noNumRunner = TaskRunner(FindContactTool(repo), PlaceCallTool(repo, dialer))

        val messages = noNumRunner.handle("call Sam")
        assertEquals(listOf("No phone number found for Sam."), messages)
        assertTrue(dialer.dialedNumbers.isEmpty())
        assertEquals(TaskState.Idle, noNumRunner.state)
    }

    @Test
    fun `denied contacts permission returns clear message and does not crash`() = runBlocking {
        val repo = FakeContactRepository()
        val deniedRunner = TaskRunner(
            findContactTool = FindContactTool(repo),
            placeCallTool = PlaceCallTool(repo, dialer),
            ensureContactsPermission = { false }
        )

        val messages = deniedRunner.handle("call brother")
        assertTrue(messages.single().contains("Contacts permission"))
        assertTrue(dialer.dialedNumbers.isEmpty())
        assertEquals(TaskState.Idle, deniedRunner.state)
    }

    @Test
    fun `unknown command in Idle returns fallback message`() = runBlocking {
        val messages = runner.handle("set an alarm")
        assertEquals(listOf("I don't understand that yet."), messages)
        assertEquals(TaskState.Idle, runner.state)
    }

    @Test
    fun `new call command while waiting switches to new person instead of repeating old candidates`() = runBlocking {
        assertEquals(
            listOf("Which one: Arun (Brother) or Karthik Anna?"),
            runner.handle("call brother")
        )
        assertTrue(runner.state is TaskState.WaitingForAnswer)

        val newCallMessages = runner.handle("call zzz")
        assertEquals(listOf("I can't find zzz. Who should I call?"), newCallMessages)
        assertEquals(TaskState.Idle, runner.state)
    }

    @Test
    fun `spoken select first while waiting picks first candidate`() = runBlocking {
        assertEquals(
            listOf("Which one: Arun (Brother) or Karthik Anna?"),
            runner.handle("call brother")
        )
        assertTrue(runner.state is TaskState.WaitingForAnswer)

        val doneMessages = runner.handle("select first")
        assertEquals(listOf("Opening dialer for Arun (Brother) (+91 98765 43210)."), doneMessages)
        assertEquals(listOf("+91 98765 43210"), dialer.dialedNumbers)
        assertEquals(TaskState.Idle, runner.state)
    }

    @Test
    fun `low-confidence phonetic match asks Did you say and dials on yes or cancels on no`() = runBlocking {
        val contacts = listOf(
            Contact(
                id = 1L,
                name = "Arun",
                phoneNumbers = listOf(PhoneNumber(101L, "+91 98765 43210", "Mobile"))
            )
        )
        val repo = FakeContactRepository(contacts = contacts, aliases = emptyMap())
        val phoneticRunner = TaskRunner(FindContactTool(repo), PlaceCallTool(repo, dialer))

        val askMessages = phoneticRunner.handle("call Varun")
        assertEquals(listOf("Did you say Arun?"), askMessages)
        assertTrue(phoneticRunner.state is TaskState.WaitingForAnswer)
        assertTrue(dialer.dialedNumbers.isEmpty())

        val noMessages = phoneticRunner.handle("no")
        assertEquals(listOf("Okay, cancelled."), noMessages)
        assertTrue(dialer.dialedNumbers.isEmpty())
        assertEquals(TaskState.Idle, phoneticRunner.state)

        assertEquals(listOf("Did you say Arun?"), phoneticRunner.handle("call Varun"))
        val yesMessages = phoneticRunner.handle("yes")
        assertEquals(listOf("Opening dialer for Arun (+91 98765 43210)."), yesMessages)
        assertEquals(listOf("+91 98765 43210"), dialer.dialedNumbers)
        assertEquals(TaskState.Idle, phoneticRunner.state)
    }

    @Test
    fun `uncertain phonetic answer while waiting asks Did you say before dialing`() = runBlocking {
        assertEquals(
            listOf("Which one: Arun (Brother) or Karthik Anna?"),
            runner.handle("call brother")
        )

        val confirmMessages = runner.handle("car thick")
        assertEquals(listOf("Did you say Karthik Anna?"), confirmMessages)
        assertTrue(runner.state is TaskState.WaitingForAnswer)
        assertTrue(dialer.dialedNumbers.isEmpty())

        val doneMessages = runner.handle("yes")
        assertEquals(listOf("Opening dialer for Karthik Anna (+91 98765 11111)."), doneMessages)
        assertEquals(listOf("+91 98765 11111"), dialer.dialedNumbers)
        assertEquals(TaskState.Idle, runner.state)
    }
}
