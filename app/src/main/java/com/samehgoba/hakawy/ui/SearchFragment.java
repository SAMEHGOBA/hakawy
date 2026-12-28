package com.samehgoba.hakawy.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textfield.TextInputEditText;
import com.samehgoba.hakawy.App;
import com.samehgoba.hakawy.R;
import com.samehgoba.hakawy.data.Repo;
import com.samehgoba.hakawy.data.Show;
import com.samehgoba.hakawy.data.Link;
import com.samehgoba.hakawy.net.ITunesClient;
import com.samehgoba.hakawy.net.YouTube;

import java.util.List;

public class SearchFragment extends Fragment {

    private TextInputEditText input;
    private RecyclerView list;
    private ProgressBar progress;
    private View empty;
    private TextView emptyTitle;
    private TextView emptyBody;
    private View linkRow;
    private SearchAdapter adapter;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pending;
    private String lastQuery = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_search, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        input = v.findViewById(R.id.search_input);
        list = v.findViewById(R.id.search_list);
        progress = v.findViewById(R.id.search_progress);
        empty = v.findViewById(R.id.search_empty);
        emptyTitle = v.findViewById(R.id.search_empty_title);
        emptyBody = v.findViewById(R.id.search_empty_body);
        linkRow = v.findViewById(R.id.link_row);
        linkRow.setOnClickListener(x -> {
            String q = input.getText() == null ? "" : input.getText().toString().trim();
            if (!q.isEmpty()) {
                addLink(q);
            }
        });

        adapter = new SearchAdapter(new SearchAdapter.Listener() {
            @Override
            public void onSubscribe(ITunesClient.Result r) {
                subscribe(r);
            }
        });
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);

        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (pending != null) {
                    handler.removeCallbacks(pending);
                }
                final String q = s == null ? "" : s.toString().trim();
                linkRow.setVisibility(q.startsWith("http") ? View.VISIBLE : View.GONE);
                if (q.length() < 2) {
                    return;
                }
                pending = new Runnable() {
                    @Override
                    public void run() {
                        doSearch(q);
                    }
                };
                handler.postDelayed(pending, 450);
            }
        });
        input.setOnEditorActionListener((tv, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String q = input.getText() == null ? "" : input.getText().toString().trim();
                if (!q.isEmpty()) {
                    doSearch(q);
                }
                InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
                }
                return true;
            }
            return false;
        });
    }

    private void doSearch(final String q) {
        if (!isAdded()) {
            return;
        }
        lastQuery = q;
        progress.setVisibility(View.VISIBLE);
        empty.setVisibility(View.GONE);
        Repo.get().search(q, new Repo.Cb<List<ITunesClient.Result>>() {
            @Override
            public void ok(List<ITunesClient.Result> results) {
                if (!isAdded()) {
                    return;
                }
                progress.setVisibility(View.GONE);
                if (!q.equals(lastQuery)) {
                    return;
                }
                adapter.setItems(results);
                if (results.isEmpty()) {
                    emptyTitle.setText(getString(R.string.search_no_results, q));
                    emptyBody.setText("");
                    empty.setVisibility(View.VISIBLE);
                    list.setVisibility(View.GONE);
                } else {
                    empty.setVisibility(View.GONE);
                    list.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void fail(Exception e) {
                if (!isAdded()) {
                    return;
                }
                progress.setVisibility(View.GONE);
                emptyTitle.setText(R.string.search_failed);
                emptyBody.setText("");
                empty.setVisibility(View.VISIBLE);
                list.setVisibility(View.GONE);
            }
        });
    }

    /** A link typed or pasted in search becomes a library row, or a subscription when it has a feed. */
    private void addLink(final String link) {
        if (YouTube.isYouTube(link)) {
            Repo.get().saveYoutubeLink(link, new Repo.Cb<Link>() {
                @Override
                public void ok(Link l) {
                    if (!isAdded()) {
                        return;
                    }
                    Ui.toast(requireContext(), getString(R.string.youtube_saved));
                }

                @Override
                public void fail(Exception e) {
                    if (isAdded()) {
                        Ui.toast(requireContext(), getString(R.string.error_generic));
                    }
                }
            });
            return;
        }
        Repo.get().subscribe(link, new Repo.Cb<Show>() {
            @Override
            public void ok(Show show) {
                if (!isAdded()) {
                    return;
                }
                Ui.toast(requireContext(), getString(R.string.subscribed_toast, show.title));
            }

            @Override
            public void fail(Exception e) {
                if (!isAdded()) {
                    return;
                }
                if (e instanceof com.samehgoba.hakawy.net.FeedResolver.ResolveError
                        && ((com.samehgoba.hakawy.net.FeedResolver.ResolveError) e).kind == com.samehgoba.hakawy.net.FeedResolver.Kind.YOUTUBE) {
                    Ui.openYoutube(requireContext(), link);
                    return;
                }
                Ui.toast(requireContext(), Ui.messageFor(requireContext(), e));
            }
        });
    }

    private void subscribe(final ITunesClient.Result r) {
        if (r.feedUrl == null || r.feedUrl.isEmpty()) {
            Ui.toast(requireContext(), getString(R.string.resolve_no_feed));
            return;
        }
        if (App.get().db().showByFeed(r.feedUrl) != null) {
            adapter.setSubscribed(r.feedUrl);
            Ui.toast(requireContext(), getString(R.string.already_subscribed, r.title));
            return;
        }
        adapter.setBusy(r.feedUrl);
        Repo.get().subscribeFeed(r.feedUrl, new Repo.Cb<Show>() {
            @Override
            public void ok(Show show) {
                if (!isAdded()) {
                    return;
                }
                adapter.setSubscribed(r.feedUrl);
                Ui.toast(requireContext(), getString(R.string.subscribed_toast, show.title));
            }

            @Override
            public void fail(Exception e) {
                if (!isAdded()) {
                    return;
                }
                adapter.clearBusy(r.feedUrl);
                Ui.toast(requireContext(), getString(R.string.error_generic));
            }
        });
    }
}
