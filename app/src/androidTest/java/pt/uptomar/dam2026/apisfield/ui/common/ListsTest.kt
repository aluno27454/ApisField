package pt.uptomar.dam2026.apisfield.ui.common

import android.os.Parcelable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Testes de [submitKeepingTop], numa lista de 100 px por linha, com espaço para 5 linhas. */
@RunWith(AndroidJUnit4::class)
class ListsTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private class Texts : ListAdapter<String, RecyclerView.ViewHolder>(
        object : DiffUtil.ItemCallback<String>() {
            override fun areItemsTheSame(old: String, new: String) = old == new
            override fun areContentsTheSame(old: String, new: String) = old == new
        },
    ) {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            object : RecyclerView.ViewHolder(
                TextView(parent.context).apply { layoutParams = ViewGroup.LayoutParams(MATCH, ROW) },
            ) {}

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            (holder.itemView as TextView).text = getItem(position)
        }
    }

    private lateinit var list: RecyclerView
    private lateinit var adapter: Texts

    /**
     * Uma lista nova, ainda vazia, como a de um ecrã acabado de criar. Com [saved], repõe a posição
     * que a lista anterior tinha, como faz o Android ao rodar o telemóvel.
     */
    private fun newList(saved: Parcelable? = null) = instrumentation.runOnMainSync {
        adapter = Texts()
        list = RecyclerView(instrumentation.targetContext).apply {
            layoutManager = LinearLayoutManager(context).apply { saved?.let(::onRestoreInstanceState) }
            adapter = this@ListsTest.adapter
        }
    }

    /** Mostra [items] e espera que a lista fique desenhada com eles. */
    private fun show(items: List<String>) {
        instrumentation.runOnMainSync { list.submitKeepingTop(adapter, items) }
        // A comparação das listas corre noutra thread; o resultado volta depois à thread principal.
        val until = System.currentTimeMillis() + 5_000
        while (adapter.currentList != items && System.currentTimeMillis() < until) {
            instrumentation.waitForIdleSync()
            Thread.sleep(20)
        }
        instrumentation.waitForIdleSync()
        assertEquals(items, adapter.currentList)
        layOut()
    }

    private fun layOut() = instrumentation.runOnMainSync {
        list.measure(
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(5 * ROW, View.MeasureSpec.EXACTLY),
        )
        list.layout(0, 0, 1000, 5 * ROW)
    }

    private fun firstVisible(): Int {
        var position = -1
        instrumentation.runOnMainSync {
            position = (list.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition()
        }
        return position
    }

    private val older = (1..20).map { "visita $it" }

    @Test
    fun aNewItemAtTheTopIsVisibleWhenTheListWasAtTheTop() {
        newList()
        show(older)

        show(listOf("visita nova") + older)

        assertEquals(0, firstVisible())
    }

    @Test
    fun aNewItemAtTheTopDoesNotMoveAListScrolledDown() {
        newList()
        show(older)
        instrumentation.runOnMainSync { list.scrollToPosition(10) }
        layOut()
        val before = firstVisible()
        assertTrue(before > 0)

        show(listOf("visita nova") + older)

        // Quem estava a ler mais abaixo não é levado para o topo.
        assertTrue(firstVisible() > 0)
    }

    @Test
    fun rotatingTheScreenKeepsTheListWhereItWas() {
        newList()
        show(older)
        instrumentation.runOnMainSync { list.scrollToPosition(10) }
        layOut()
        var saved: Parcelable? = null
        instrumentation.runOnMainSync { saved = list.layoutManager!!.onSaveInstanceState() }

        newList(saved)
        show(older)

        // A lista nova ainda não tinha linhas desenhadas, mas não estava no topo: estava a meio.
        assertTrue(firstVisible() > 0)
    }

    private companion object {
        const val ROW = 100
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    }
}
