package com.example.myappy

import android.app.Activity
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.Fragment

class InstructionPageFragment : Fragment() {

    private var imageResId: Int = 0
    private var textResId: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            imageResId = it.getInt(ARG_IMAGE_RES_ID)
            textResId = it.getInt(ARG_TEXT_RES_ID)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        val view = inflater.inflate(R.layout.fragment_instruction_page, container, false)

        val imageView: ImageView = view.findViewById(R.id.instructionImage)
        val textView: TextView = view.findViewById(R.id.instructionText)

        if (imageResId != 0) {
            imageView.setImageResource(imageResId)
        } else {
            // Можно скрыть ImageView, если изображение не нужно
            imageView.visibility = View.GONE
        }

        if (textResId != 0) {
            textView.setText(textResId)
        }

        // Показываем кнопку "Играть" на последней странице
        val playButton: android.widget.Button = view.findViewById(R.id.playButton)
        if (imageResId != 0 && textResId == R.string.new_last_page_text) {
            playButton.visibility = View.VISIBLE
            playButton.setOnClickListener {
                // Возвращаем RESULT_OK и закрываем инструкцию, чтобы игра возобновилась
                activity?.setResult(Activity.RESULT_OK)
                activity?.finish()
            }
        } else {
            playButton.visibility = View.GONE
        }

        return view
    }

    companion object {
        private const val ARG_IMAGE_RES_ID = "imageResId"
        private const val ARG_TEXT_RES_ID = "textResId"

        @JvmStatic
        fun newInstance(imageResId: Int, textResId: Int) =
            InstructionPageFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_IMAGE_RES_ID, imageResId)
                    putInt(ARG_TEXT_RES_ID, textResId)
                }
            }
    }
} 