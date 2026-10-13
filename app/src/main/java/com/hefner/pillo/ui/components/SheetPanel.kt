package com.hefner.pillo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * ux43 issue 5 (vs play-03): the app's one panel contract — a named container that
 * says what the sheet IS before it says what is in it, plus an action row whose
 * traversal order is a decision (focusGroup) rather than tree order.
 *
 * Ten ModalBottomSheet/AlertDialog sites across six files, zero focus contract so far.
 * play-03's rule: a panel's affordances must be reachable by one reading path. This
 * hoists the contract the loop already owns the shape of (RowGroupPanel,
 * SectionHeader), so the ten sites read one owner.
 */
@Composable
fun SheetPanel(
    title: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    actions: @Composable (RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            // One announcement: the container names the sheet. Visible title is
            // cleared so the same string cannot be said twice.
            .semantics { contentDescription = title },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clearAndSetSemantics { },
        )
        if (sub != null) {
            Text(
                sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        content()
        if (actions != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                // Traversal order == visual order (ux43 issue 5): the reader who
                // swipes past the panel lands here, and walks it left to right.
                modifier = Modifier
                    .padding(top = 12.dp)
                    .semantics {
                        contentDescription = "Actions"
                        // Compose 1.7.6 has no `focusGroup` accessor (it is the newer
                        // API the fix field named). The equivalent contract this version
                        // does ship is an explicit traversal GROUP with an explicit
                        // index — which is what "left-right traversal matches the visual
                        // order" means as a property the accessibility service reads.
                        isTraversalGroup = true
                        traversalIndex = 1f
                    },
                content = actions,
            )
        }
    }
}
