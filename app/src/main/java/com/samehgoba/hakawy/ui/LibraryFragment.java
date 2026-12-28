package com.samehgoba.hakawy.ui;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.samehgoba.hakawy.App;
import com.samehgoba.hakawy.R;
import com.samehgoba.hakawy.data.Episode;
import com.samehgoba.hakawy.data.Repo;
import com.samehgoba.hakawy.data.Show;
import com.samehgoba.hakawy.net.FeedResolver;
import com.samehgoba.hakawy.net.YouTube;
import com.samehgoba.hakawy.data.Link;

import java.util.List;

public class LibraryFragment extends Fragment {

    private RecyclerView list;
    private SwipeRefreshLayout refresh;
    private View empty;
    private ShowAdapter showAdapter;
    private ContinueAdapter continueAdapter;
    private LinkAdapter linkAdapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_library, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        list = v.findViewById(R.id.list);
        refresh = v.findViewById(R.id.refresh);
        empty = v.findViewById(R.id.empty);

        showAdapter = new ShowAdapter(new ShowAdapter.Listener() {
            @Override
            public void onShow(Show s) {
                startActivity(ShowActivity.intent(requireContext(), s.id));
            }
        });
        continueAdapter = new ContinueAdapter(new ContinueAdapter.Listener() {
            @Override
            public void onResume(Episode e) {
                com.samehgoba.hakawy.playback.PlayerCtl.get().play(requireContext(), e);
                startActivity(new android.content.Intent(requireContext(), PlayerActivity.class));
            }
        });
        linkAdapter = new LinkAdapter();
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(new ConcatAdapter(continueAdapter, linkAdapter, showAdapter));

        refresh.setOnRefreshListener(new SwipeRefreshLayout.OnRefreshListener() {
            @Override
            public void onRefresh() {
                refreshLibrary();
            }
        });

        FloatingActionButton fab = v.findViewById(R.id.fab_add);
        fab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View x) {
                showPasteDialog();
            }
        });
        v.findViewById(R.id.empty_search).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View x) {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).goToSearch();
                }
            }
        });
        v.findViewById(R.id.empty_paste).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View x) {
                showPasteDialog();
            }
        });

        load();
    }

    @Override
    public void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        if (list == null) {
            return;
        }
        List<Show> shows = App.get().db().shows();
        showAdapter.setItems(shows);
        linkAdapter.setItems(App.get().db().links());
        continueAdapter.setEpisode(App.get().db().continueListening());
        boolean isEmpty = shows.isEmpty() && App.get().db().links().isEmpty();
        empty.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        list.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
    }

    private void refreshLibrary() {
        Repo.get().refreshAll(new Repo.Cb<Integer>() {
            @Override
            public void ok(Integer added) {
                if (!isAdded()) {
                    return;
                }
                refresh.setRefreshing(false);
                load();
                Ui.toast(requireContext(), getString(R.string.refreshed));
            }

            @Override
            public void fail(Exception e) {
                if (!isAdded()) {
                    return;
                }
                refresh.setRefreshing(false);
                Ui.toast(requireContext(), getString(R.string.refresh_failed));
            }
        });
    }

    void showPasteDialog() {
        View content = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_paste, null);
        final EditText input = content.findViewById(R.id.paste_input);
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.paste_title)
                .setView(content)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.add, (d, w) -> {
                    String link = input.getText() == null ? "" : input.getText().toString().trim();
                    if (TextUtils.isEmpty(link)) {
                        return;
                    }
                    addLink(link);
                })
                .show();
    }

    void addLink(final String link) {
        if (YouTube.isYouTube(link)) {
            final Toast saving = Toast.makeText(requireContext(), R.string.resolving, Toast.LENGTH_SHORT);
            saving.show();
            Repo.get().saveYoutubeLink(link, new Repo.Cb<Link>() {
                @Override
                public void ok(Link l) {
                    saving.cancel();
                    if (!isAdded()) {
                        return;
                    }
                    load();
                    Ui.toast(requireContext(), getString(R.string.youtube_saved));
                }

                @Override
                public void fail(Exception e) {
                    saving.cancel();
                    if (isAdded()) {
                        Ui.toast(requireContext(), getString(R.string.error_generic));
                    }
                }
            });
            return;
        }
        final Toast working = Toast.makeText(requireContext(), R.string.resolving, Toast.LENGTH_SHORT);
        working.show();
        Repo.get().subscribe(link, new Repo.Cb<Show>() {
            @Override
            public void ok(Show show) {
                working.cancel();
                if (!isAdded()) {
                    return;
                }
                load();
                int msg = show.alreadyThere ? R.string.already_subscribed : R.string.subscribed_toast;
                Ui.toast(requireContext(), getString(msg, show.title));
            }

            @Override
            public void fail(Exception e) {
                working.cancel();
                if (!isAdded()) {
                    return;
                }
                if (e instanceof FeedResolver.ResolveError
                        && ((FeedResolver.ResolveError) e).kind == FeedResolver.Kind.YOUTUBE) {
                    Ui.openYoutube(requireContext(), link);
                    return;
                }
                Ui.toast(requireContext(), Ui.messageFor(requireContext(), e));
            }
        });
    }
}
