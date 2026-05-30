package com.coco.digitalclasstreasurer

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class StudentAdapter(private var students: List<Student>, private val onDelete: (Student) -> Unit) :
    RecyclerView.Adapter<StudentAdapter.StudentViewHolder>() {

    class StudentViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tvStudentName)
        val tvGender: TextView = view.findViewById(R.id.tvStudentGender)
        val tvId: TextView = view.findViewById(R.id.tvStudentId)
        val btnDelete: View = view.findViewById(R.id.btnDeleteStudent)
    }

    fun updateData(newStudents: List<Student>) {
        students = newStudents
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StudentViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_student, parent, false)
        return StudentViewHolder(view)
    }

    override fun onBindViewHolder(holder: StudentViewHolder, position: Int) {
        val student = students[position]
        holder.tvName.text = student.name
        holder.tvGender.text = if (student.gender == "L") "Laki-laki" else "Perempuan"
        holder.tvId.text = if (student.studentId.isNotEmpty()) student.studentId else "-"
        
        holder.btnDelete.setOnClickListener { onDelete(student) }
    }

    override fun getItemCount(): Int = students.size
}
