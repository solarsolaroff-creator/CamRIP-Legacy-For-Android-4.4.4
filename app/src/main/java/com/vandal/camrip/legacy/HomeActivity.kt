package com.vandal.camrip.legacy

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.vandal.camrip.legacy.data.Project
import com.vandal.camrip.legacy.data.ProjectRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HomeActivity : AppCompatActivity() {
    private lateinit var repo: ProjectRepository
    private lateinit var list: ListView
    private lateinit var empty: TextView
    private var items: List<Project> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)
        repo = ProjectRepository(this)
        list = findViewById(R.id.projectList)
        empty = findViewById(R.id.emptyText)

        findViewById<Button>(R.id.btnNew).setOnClickListener {
            val p = Project(System.currentTimeMillis(), "Проект ${items.size + 1}", System.currentTimeMillis(), System.currentTimeMillis())
            repo.saveProject(p)
            openEditor(p.id)
        }

        list.setOnItemClickListener { _, _, pos, _ -> openEditor(items[pos].id) }
        list.setOnItemLongClickListener { _, _, pos, _ ->
            repo.deleteProject(items[pos].id)
            reload()
            true
        }
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun reload() {
        items = repo.loadProjects()
        empty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        list.adapter = object : BaseAdapter() {
            override fun getCount() = items.size
            override fun getItem(position: Int) = items[position]
            override fun getItemId(position: Int) = items[position].id
            override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
                val v = convertView ?: LayoutInflater.from(this@HomeActivity).inflate(R.layout.item_project, parent, false)
                val p = items[position]
                v.findViewById<TextView>(R.id.projectName).text = p.name
                val date = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(p.updatedAt))
                val meta = when {
                    p.clipUri.isBlank() -> "Пустой проект • $date"
                    p.clipType == "image" -> "Фото • фильтр: ${p.filter} • $date"
                    else -> "Видео • фильтр: ${p.filter} • $date"
                }
                v.findViewById<TextView>(R.id.projectMeta).text = meta
                return v
            }
        }
    }

    private fun openEditor(id: Long) {
        startActivity(Intent(this, EditorActivity::class.java).putExtra("projectId", id))
    }
}
