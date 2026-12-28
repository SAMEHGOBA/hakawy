package com.samehgoba.hakawy.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.imageview.ShapeableImageView;
import com.samehgoba.hakawy.App;
import com.samehgoba.hakawy.R;
import com.samehgoba.hakawy.data.Link;
import com.samehgoba.hakawy.util.Img;

import java.util.ArrayList;
import java.util.List;

public class LinkAdapter extends RecyclerView.Adapter<LinkAdapter.VH> {

    private final List<Link> items = new ArrayList<>();

    public void setItems(List<Link> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_link, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        final Link l = items.get(position);
        h.title.setText(l.title);
        h.sub.setText(R.string.youtube_row_sub);
        Img.load(h.image, l.thumb);
        h.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.openYoutube(v.getContext(), l.url);
            }
        });
        h.itemView.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                final Context c = v.getContext();
                new AlertDialog.Builder(c)
                        .setMessage(R.string.remove_link_confirm)
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.delete, (d, w) -> {
                            App.get().db().deleteLink(l.id);
                            items.remove(l);
                            notifyDataSetChanged();
                        })
                        .show();
                return true;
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
        final TextView sub;

        VH(View v) {
            super(v);
            image = v.findViewById(R.id.link_image);
            title = v.findViewById(R.id.link_title);
            sub = v.findViewById(R.id.link_sub);
        }
    }
}
