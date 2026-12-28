package com.samehgoba.hakawy.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.samehgoba.hakawy.R;
import com.samehgoba.hakawy.data.Episode;
import com.samehgoba.hakawy.util.Fmt;

import java.util.ArrayList;
import java.util.List;

public class EpisodeAdapter extends RecyclerView.Adapter<EpisodeAdapter.VH> {

    public interface Listener {
        void onPlay(Episode e);

        void onMore(Episode e, View anchor);
    }

    private final List<Episode> items = new ArrayList<>();
    private final Listener listener;

    public EpisodeAdapter(Listener l) {
        this.listener = l;
    }

    public void setItems(List<Episode> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_episode, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        final Episode e = items.get(position);
        h.title.setText(e.title);
        StringBuilder meta = new StringBuilder();
        String d = Fmt.date(e.pubDate);
        if (!d.isEmpty()) {
            meta.append(d);
        }
        String len = Fmt.duration(e.durationMs);
        if (!len.isEmpty()) {
            if (meta.length() > 0) {
                meta.append(" • ");
            }
            meta.append(len);
        }
        if (e.downloaded == 1) {
            if (meta.length() > 0) {
                meta.append(" • ");
            }
            meta.append(h.itemView.getContext().getString(R.string.downloaded));
        }
        h.meta.setText(meta.toString());
        h.dot.setBackgroundResource(e.played == 1 ? R.drawable.dot_played : R.drawable.dot_unplayed);
        h.title.setAlpha(e.played == 1 ? 0.6f : 1f);
        if (e.positionMs > 15000 && e.played == 0 && e.durationMs > 0) {
            h.progressBox.setVisibility(View.VISIBLE);
            h.progress.setProgress((int) Math.min(100, e.positionMs * 100 / e.durationMs));
        } else {
            h.progressBox.setVisibility(View.GONE);
        }
        h.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) {
                    listener.onPlay(e);
                }
            }
        });
        h.more.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) {
                    listener.onMore(e, v);
                }
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView meta;
        final View dot;
        final ImageButton more;
        final View progressBox;
        final ProgressBar progress;

        VH(View v) {
            super(v);
            title = v.findViewById(R.id.ep_title);
            meta = v.findViewById(R.id.ep_meta);
            dot = v.findViewById(R.id.ep_dot);
            more = v.findViewById(R.id.ep_more);
            progressBox = v.findViewById(R.id.ep_progress_box);
            progress = v.findViewById(R.id.ep_progress);
        }
    }
}
