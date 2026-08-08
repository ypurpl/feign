package purpl.feign.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/** Long-pressing an icon-only button shows its description as a Toast hint. */
fun Modifier.longPressHint(context: Context, description: String?): Modifier =
    if (description.isNullOrBlank()) this
    else this.pointerInput(description) {
        detectTapGestures(onLongPress = { Toast.makeText(context, description, Toast.LENGTH_SHORT).show() })
    }
