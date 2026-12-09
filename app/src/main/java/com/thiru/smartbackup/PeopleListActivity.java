package com.thiru.smartbackup;

import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PeopleListActivity extends AppCompatActivity {

    private RecyclerView rvPeople;
    private LinearLayout tvEmptyState;

    private AppDatabase database;
    private ExecutorService executor;
    private List<PersonWithCount> peopleList;
    private PeopleAdapter adapter;

    private static final int[] AVATAR_COLORS = {
            0xFF4285F4,
            0xFF6C63FF,
            0xFF00BFA5,
            0xFFFF6B6B,
            0xFFFF9800,
            0xFF2E7D32,
            0xFF1565C0,
            0xFF6A1B9A
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_people_list);

        initViews();
        initData();
        loadPeople();
    }

    private void initViews() {
        rvPeople     = findViewById(R.id.rvPeople);
        tvEmptyState = findViewById(R.id.tvEmptyState);

        rvPeople.setLayoutManager(
                new LinearLayoutManager(this));
    }

    private void initData() {
        database   = AppDatabase.getInstance(this);
        executor   = Executors.newSingleThreadExecutor();
        peopleList = new ArrayList<>();
        adapter    = new PeopleAdapter();

        rvPeople.setAdapter(adapter);
    }

    private void loadPeople() {
        executor.execute(() -> {

            List<Person> persons =
                    database.personDao().getAllPersons();

            peopleList.clear();

            for (Person person : persons) {
                int count = database.personDao()
                        .getEmbeddingCount(person.getId());
                peopleList.add(
                        new PersonWithCount(person, count));
            }

            runOnUiThread(() -> {
                if (peopleList.isEmpty()) {
                    tvEmptyState.setVisibility(View.VISIBLE);
                    rvPeople.setVisibility(View.GONE);
                } else {
                    tvEmptyState.setVisibility(View.GONE);
                    rvPeople.setVisibility(View.VISIBLE);
                    adapter.notifyDataSetChanged();
                }
            });
        });
    }

    private void deletePerson(Person person, int position) {

        new AlertDialog.Builder(this)
                .setTitle("Delete " + person.getName() + "?")
                .setMessage(
                        "All face data for this person "
                                + "will be permanently deleted.")
                .setPositiveButton("Delete",
                        (dialog, which) -> {
                            executor.execute(() -> {
                                database.personDao()
                                        .deletePerson(person);

                                runOnUiThread(() -> {
                                    peopleList.remove(position);
                                    adapter.notifyItemRemoved(position);

                                    Toast.makeText(this,
                                            person.getName() + " deleted",
                                            Toast.LENGTH_SHORT).show();

                                    if (peopleList.isEmpty()) {
                                        tvEmptyState.setVisibility(
                                                View.VISIBLE);
                                        rvPeople.setVisibility(View.GONE);
                                    }
                                });
                            });
                        })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private int getAvatarColor(String name) {
        if (name == null || name.isEmpty()) {
            return AVATAR_COLORS[0];
        }
        int index = Math.abs(
                name.charAt(0)) % AVATAR_COLORS.length;
        return AVATAR_COLORS[index];
    }

    // =========================
    // ADAPTER
    // ✅ Fixed generics syntax
    // =========================

    private class PeopleAdapter
            extends RecyclerView.Adapter<PeopleAdapter.ViewHolder> {

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(
                @NonNull ViewGroup parent,
                int viewType) {

            View view = LayoutInflater
                    .from(parent.getContext())
                    .inflate(
                            R.layout.item_person,
                            parent,
                            false);

            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(
                @NonNull ViewHolder holder,
                int position) {

            PersonWithCount item = peopleList.get(position);
            Person person = item.person;

            // Avatar
            String initial = person.getName()
                    .substring(0, 1)
                    .toUpperCase();

            holder.tvAvatar.setText(initial);

            GradientDrawable avatarBg =
                    new GradientDrawable();
            avatarBg.setShape(GradientDrawable.OVAL);
            avatarBg.setColor(
                    getAvatarColor(person.getName()));
            holder.tvAvatar.setBackground(avatarBg);

            // Info
            holder.tvPersonName.setText(
                    person.getName());

            holder.tvLinkedAccount.setText(
                    "📧 " + person.getLinkedAccount());

            holder.tvFaceCount.setText(
                    "📸 " + item.embeddingCount
                            + " face scan"
                            + (item.embeddingCount != 1
                            ? "s" : ""));

            // Delete
            holder.btnDelete.setOnClickListener(v ->
                    deletePerson(
                            person,
                            holder.getAdapterPosition()));
        }

        @Override
        public int getItemCount() {
            return peopleList.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {

            TextView tvAvatar;
            TextView tvPersonName;
            TextView tvLinkedAccount;
            TextView tvFaceCount;
            TextView btnDelete;

            ViewHolder(View itemView) {
                super(itemView);

                tvAvatar        = itemView.findViewById(
                        R.id.tvAvatar);
                tvPersonName    = itemView.findViewById(
                        R.id.tvPersonName);
                tvLinkedAccount = itemView.findViewById(
                        R.id.tvLinkedAccount);
                tvFaceCount     = itemView.findViewById(
                        R.id.tvFaceCount);
                btnDelete       = itemView.findViewById(
                        R.id.btnDelete);
            }
        }
    }

    private static class PersonWithCount {

        Person person;
        int embeddingCount;

        PersonWithCount(Person person, int embeddingCount) {
            this.person         = person;
            this.embeddingCount = embeddingCount;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (executor != null) executor.shutdown();
    }
}