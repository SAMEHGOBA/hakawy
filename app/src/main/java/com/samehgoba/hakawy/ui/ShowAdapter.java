package com.samehgoba.hakawy.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.imageview.ShapeableImageView;
import com.samehgoba.hakawy.R;
import com.samehgoba.hakawy.data.Show;
import com.samehgoba.hakawy.util.Img;

import java.util.ArrayList;
import java.util.List;

public class ShowAdapter extends RecyclerView.Adapter<ShowAdapter.VH> {

    public interface Listener {
        void onShow(Show s);
    }

    private final List<Show> items = new ArrayList<>();
    private final Listener listener;

    public ShowAdapter(Listener l) {
        this.listener = l;
    }

    public void setItems(List<Show> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_show, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        final Show s = items.get(position);
        h.title.setText(s.title);
        h.author.setText(s.author == null ? "" : s.author);
        Img.load(h.image, s.image);
        if (s.unplayed > 0) {
            h.unplayed.setText(h.itemView.getContext().getString(R.string.new_episodes, s.unplayed));
        } else {
            h.unplayed.setText(R.string.no_new_episodes);
        }
        h.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) {
                    listener.onShow(s);
                }
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final ShapeableImageView image;
        final TextView title;
        final TextView author;
        final TextView unplayed;

        VH(View v) {
            super(v);
            image = v.findViewById(R.id.show_image);
            title = v.findViewById(R.id.show_title);
            author = v.findViewById(R.id.show_author);
            unplayed = v.findViewById(R.id.show_unplayed);
        }
    }
}
