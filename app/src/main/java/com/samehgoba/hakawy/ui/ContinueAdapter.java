package com.samehgoba.hakawy.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.imageview.ShapeableImageView;
import com.samehgoba.hakawy.R;
import com.samehgoba.hakawy.data.Episode;
import com.samehgoba.hakawy.util.Img;

/** One card at the top of the library: the episode he stopped in the middle of. */
public class ContinueAdapter extends RecyclerView.Adapter<ContinueAdapter.VH> {

    public interface Listener {
        void onResume(Episode e);
    }

    private Episode episode;
    private final Listener listener;

    public ContinueAdapter(Listener l) {
        this.listener = l;
    }

    public void setEpisode(Episode e) {
        this.episode = e;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_continue, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        if (episode == null) {
            return;
        }
        h.title.setText(episode.title);
        Img.load(h.image, episode.showImage);
        int pct = 0;
        if (episode.durationMs > 0) {
            pct = (int) Math.min(100, episode.positionMs * 100 / episode.durationMs);
        }
        h.progress.setProgress(pct);
        View.OnClickListener click = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) {
                    listener.onResume(episode);
                }
            }
        };
        h.itemView.setOnClickListener(click);
        h.play.setOnClickListener(click);
    }

    @Override
    public int getItemCount() {
        return episode == null ? 0 : 1;
    }

    static class VH extends RecyclerView.ViewHolder {
        final ShapeableImageView image;
        final TextView title;
        final ProgressBar progress;
        final ImageButton play;

        VH(View v) {
            super(v);
            image = v.findViewById(R.id.cont_image);
            title = v.findViewById(R.id.cont_title);
            progress = v.findViewById(R.id.cont_progress);
            play = v.findViewById(R.id.cont_play);
        }
    }
}
