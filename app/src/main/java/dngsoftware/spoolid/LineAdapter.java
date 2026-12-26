package dngsoftware.spoolid;

import android.annotation.SuppressLint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import dngsoftware.spoolid.databinding.ItemLineBinding;
import java.util.ArrayList;
import java.util.List;

/** List of simple lines: filaments, printers and Spoolman spools all look the same. */
final class LineAdapter<T> extends RecyclerView.Adapter<LineAdapter.Holder> {

    interface Binder<T> { void bind(ItemLineBinding line, T item); }

    private List<T> items = new ArrayList<>();
    private final Binder<T> binder;

    LineAdapter(Binder<T> binder) { this.binder = binder; }

    @SuppressLint("NotifyDataSetChanged")
    void show(List<T> items) {
        this.items = new ArrayList<>(items);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        return new Holder(ItemLineBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        ItemLineBinding line = holder.line;
        line.dot.setVisibility(View.GONE);
        line.check.setVisibility(View.GONE);
        line.action.setVisibility(View.GONE);
        line.more.setVisibility(View.GONE);
        line.sub.setVisibility(View.GONE);
        line.getRoot().setOnClickListener(null);
        line.getRoot().setClickable(false);
        binder.bind(line, items.get(position));
        line.sub.setVisibility(line.sub.length() > 0 ? View.VISIBLE : View.GONE);
    }

    @Override
    public int getItemCount() { return items.size(); }

    static final class Holder extends RecyclerView.ViewHolder {
        final ItemLineBinding line;

        Holder(ItemLineBinding line) {
            super(line.getRoot());
            this.line = line;
        }
    }
}
