package com.example.sptt;


import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.sptt.R;
import com.example.sptt.models.User;
import java.util.List;

public class UserAdapter extends RecyclerView.Adapter<UserAdapter.UserViewHolder> {

    private List<User> userList;

    public UserAdapter(List<User> userList) {
        this.userList = userList;
    }

    /** Called when RecyclerView needs a new ViewHolder (inflates item_user.xml) */
    @NonNull
    @Override
    public UserViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_user, parent, false);
        return new UserViewHolder(view);
    }

    /** Called to bind data from a User object to a ViewHolder */
    @Override
    public void onBindViewHolder(@NonNull UserViewHolder holder, int position) {
        User user = userList.get(position);
        holder.tvName.setText("👤 " + user.getFullName());
        holder.tvEmail.setText("✉️ " + user.getEmail());

        // Show extra info if available (driver: license/route, passenger: address)
        if (user.getExtra() != null && !user.getExtra().isEmpty()) {
            holder.tvExtra.setVisibility(View.VISIBLE);
            holder.tvExtra.setText("ℹ️ " + user.getExtra());
        } else {
            holder.tvExtra.setVisibility(View.GONE);
        }

        holder.tvDate.setText("📅 Registered: " + user.getCreatedAt());
    }

    @Override
    public int getItemCount() {
        return userList.size();
    }

    /** Updates the list and refreshes the RecyclerView */
    public void updateData(List<User> newList) {
        this.userList = newList;
        notifyDataSetChanged();
    }

    /** ViewHolder — holds references to the views inside each item */
    static class UserViewHolder extends RecyclerView.ViewHolder {
        TextView tvName, tvEmail, tvExtra, tvDate;

        UserViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName  = itemView.findViewById(R.id.tvName);
            tvEmail = itemView.findViewById(R.id.tvEmail);
            tvExtra = itemView.findViewById(R.id.tvExtra);
            tvDate  = itemView.findViewById(R.id.tvDate);
        }
    }
}