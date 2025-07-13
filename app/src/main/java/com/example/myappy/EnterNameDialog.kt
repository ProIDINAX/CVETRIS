package com.example.myappy

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.Window
import android.widget.Button
import android.widget.EditText
import android.widget.TextView

class EnterNameDialog(
    context: Context,
    private val onNameEntered: (String) -> Unit
) : Dialog(context) {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setContentView(R.layout.dialog_enter_name)
        setCancelable(false)

        val nameEditText = findViewById<EditText>(R.id.nameEditText)
        val okButton = findViewById<Button>(R.id.okButton)
        val title = findViewById<TextView>(R.id.dialogTitle)

        okButton.setOnClickListener {
            val name = nameEditText.text.toString().trim()
            onNameEntered(if (name.isNotEmpty()) name else "Игрок")
            dismiss()
        }
    }
} 