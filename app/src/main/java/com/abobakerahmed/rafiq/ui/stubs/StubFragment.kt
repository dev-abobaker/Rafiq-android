package com.abobakerahmed.rafiq.ui.stubs

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.abobakerahmed.rafiq.R

/** Placeholder screens for the parts that come after this milestone, built to be replaced in place. */
class StubFragment : Fragment() {

    companion object {
        private const val ARG_ICON = "icon"
        private const val ARG_TITLE = "title"
        private const val ARG_BODY = "body"

        fun newInstance(icon: Int, title: Int, body: Int) = StubFragment().apply {
            arguments = Bundle().apply {
                putInt(ARG_ICON, icon)
                putInt(ARG_TITLE, title)
                putInt(ARG_BODY, body)
            }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_stub, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val args = requireArguments()
        view.findViewById<ImageView>(R.id.stub_icon).setImageResource(args.getInt(ARG_ICON))
        view.findViewById<TextView>(R.id.stub_title).setText(args.getInt(ARG_TITLE))
        view.findViewById<TextView>(R.id.stub_body).setText(args.getInt(ARG_BODY))
    }
}
