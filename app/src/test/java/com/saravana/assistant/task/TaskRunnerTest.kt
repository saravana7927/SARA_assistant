package com.saravana.assistant.task

import com.saravana.assistant.contacts.FakeContactRepository
import com.saravana.assistant.tools.FindContactTool
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TaskRunnerTest {

    private lateinit var runner: TaskRunner

    @Before
    fun setUp() {
        val tool = FindContactTool(FakeContactRepository())
        runner = TaskRunner(tool)
    }

    @Test
    fun `call brother asks question and 2 picks Karthik`() = runBlocking {
        val askMessages = runner.handle("call brother")
        assertEquals(listOf("Which one: Arun (Brother) or Karthik Anna?"), askMessages)
        assertTrue(runner.state is TaskState.WaitingForAnswer)

        val doneMessages = runner.handle("2")
        assertEquals(listOf("Would call Karthik Anna (2)"), doneMessages)
        assertEquals(TaskState.Idle, runner.state)
    }

    @Test
    fun `unclear reply banana asks question again and keeps waiting`() = runBlocking {
        val question = "Which one: Arun (Brother) or Karthik Anna?"
        assertEquals(listOf(question), runner.handle("call brother"))

        val retryMessages = runner.handle("banana")
        assertEquals(listOf(question), retryMessages)
        assertTrue(runner.state is TaskState.WaitingForAnswer)

        val resolvedMessages = runner.handle("Arun")
        assertEquals(listOf("Would call Arun (Brother) (1)"), resolvedMessages)
        assertEquals(TaskState.Idle, runner.state)
    }

    @Test
    fun `cancel returns to Idle`() = runBlocking {
        runner.handle("call brother")
        assertTrue(runner.state is TaskState.WaitingForAnswer)

        val cancelMessages = runner.handle("cancel")
        assertEquals(listOf("Okay, cancelled."), cancelMessages)
        assertEquals(TaskState.Idle, runner.state)
    }

    @Test
    fun `call zzz returns NotFound question and stays Idle`() = runBlocking {
        val messages = runner.handle("call zzz")
        assertEquals(listOf("I can't find zzz. Who should I call?"), messages)
        assertEquals(TaskState.Idle, runner.state)
    }

    @Test
    fun `unambiguous call finishes immediately`() = runBlocking {
        val messages = runner.handle("call Karthik Anna")
        assertEquals(listOf("Would call Karthik Anna (2)"), messages)
        assertEquals(TaskState.Idle, runner.state)
    }

    @Test
    fun `unknown command in Idle returns fallback message`() = runBlocking {
        val messages = runner.handle("set an alarm")
        assertEquals(listOf("I don't understand that yet."), messages)
        assertEquals(TaskState.Idle, runner.state)
    }
}
