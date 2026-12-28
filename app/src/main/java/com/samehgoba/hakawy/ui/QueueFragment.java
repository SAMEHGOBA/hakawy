package com.samehgoba.hakawy.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.samehgoba.hakawy.App;
import com.samehgoba.hakawy.R;
import com.samehgoba.hakawy.data.Episode;

public class QueueFragment extends Fragment {

    private RecyclerView list;
    private TextView empty;
    private EpisodeAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_queue, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        list = v.findViewById(R.id.queue_list);
        empty = v.findViewById(R.id.queue_empty);
        adapter = new EpisodeAdapter(new EpisodeAdapter.Listener() {
            @Override
            public void onPlay(Episode e) {
                if (e.audioUrl == null || e.audioUrl.isEmpty()) {
                    Ui.toast(requireContext(), getString(R.string.no_audio));
                    return;
                }
                com.samehgoba.hakawy.playback.PlayerCtl.get().play(requireContext(), e);
                startActivity(new android.content.Intent(requireContext(), PlayerActivity.class));
            }

            @Override
            public void onMore(Episode e, View anchor) {
                PopupMenu m = new PopupMenu(requireContext(), anchor);
                m.getMenu().add(0, 1, 0, R.string.remove_from_queue);
                m.setOnMenuItemClickListener(item -> {
                    App.get().db().removeFromQueue(e.id);
                    load();
                    return true;
                });
                m.show();
            }
        });
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
    }

    @Override
    public void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        if (adapter == null) {
            return;
        }
        java.util.List<Episode> q = App.get().db().queue();
        adapter.setItems(q);
        empty.setVisibility(q.isEmpty() ? View.VISIBLE : View.GONE);
        list.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
    }
}
