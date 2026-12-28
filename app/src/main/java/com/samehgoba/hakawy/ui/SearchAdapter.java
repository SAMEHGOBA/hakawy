package com.samehgoba.hakawy.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.imageview.ShapeableImageView;
import com.samehgoba.hakawy.R;
import com.samehgoba.hakawy.net.ITunesClient;
import com.samehgoba.hakawy.util.Img;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class SearchAdapter extends RecyclerView.Adapter<SearchAdapter.VH> {

    public interface Listener {
        void onSubscribe(ITunesClient.Result r);
    }

    private final List<ITunesClient.Result> items = new ArrayList<>();
    private final Set<String> subscribed = new HashSet<>();
    private final Set<String> busy = new HashSet<>();
    private final Listener listener;

    public SearchAdapter(Listener l) {
        this.listener = l;
    }

    public void setItems(List<ITunesClient.Result> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    public void setSubscribed(String feedUrl) {
        if (feedUrl != null) {
            subscribed.add(feedUrl);
            busy.remove(feedUrl);
            notifyDataSetChanged();
        }
    }

    public void clearBusy(String feedUrl) {
        if (feedUrl != null) {
            busy.remove(feedUrl);
            notifyDataSetChanged();
        }
    }

    public void setBusy(String feedUrl) {
        if (feedUrl != null) {
            busy.add(feedUrl);
            notifyDataSetChanged();
        }
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_search, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        final ITunesClient.Result r = items.get(position);
        h.title.setText(r.title);
        h.author.setText(r.author == null ? "" : r.author);
        Img.load(h.image, r.image);
        boolean isSub = r.feedUrl != null && subscribed.contains(r.feedUrl);
        if (isSub) {
            h.button.setText(R.string.subscribed);
            h.button.setEnabled(false);
        } else if (r.feedUrl != null && busy.contains(r.feedUrl)) {
            h.button.setText(R.string.subscribing);
            h.button.setEnabled(false);
        } else {
            h.button.setText(R.string.subscribe);
            h.button.setEnabled(true);
        }
        h.button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) {
                    listener.onSubscribe(r);
                }
            }
        });
        h.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) {
                    listener.onSubscribe(r);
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
        final MaterialButton button;

        VH(View v) {
            super(v);
            image = v.findViewById(R.id.res_image);
            title = v.findViewById(R.id.res_title);
            author = v.findViewById(R.id.res_author);
            button = v.findViewById(R.id.res_subscribe);
        }
    }
}
