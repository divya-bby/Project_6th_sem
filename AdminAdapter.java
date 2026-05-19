package com.example.sptt;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.sptt.R;
import com.example.sptt.models.AdminItem;
import java.util.List;

public class AdminAdapter extends RecyclerView.Adapter<AdminAdapter.AdminViewHolder> {

    private List<AdminItem> items;
    private OnItemActionListener listener;

    public interface OnItemActionListener {
        void onEdit(AdminItem item);
        void onDelete(AdminItem item);
    }

    public AdminAdapter(List<AdminItem> items, OnItemActionListener listener) {
        this.items    = items;
        this.listener = listener;
    }

    @NonNull
    @Override
    public AdminViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_card, parent, false);
        return new AdminViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull AdminViewHolder holder, int position) {
        AdminItem item = items.get(position);

        String letter = item.getName().isEmpty() ? "?" : item.getName().substring(0, 1).toUpperCase();
        holder.tvAvatar.setText(letter);

        holder.tvItemName.setText(item.getName());
        holder.tvItemEmail.setText(item.getEmail());
        holder.tvItemDetail1.setText(item.getDetail1());
        holder.tvItemDetail2.setText(item.getDetail2());

        if (item.getType().equals("route") || item.getDetail3().isEmpty()) {
            holder.tvItemDetail3.setVisibility(View.GONE);
        } else {
            holder.tvItemDetail3.setVisibility(View.VISIBLE);
            holder.tvItemDetail3.setText(item.getDetail3());
        }

        if (item.getType().equals("passenger")) {
            holder.btnEdit.setVisibility(View.GONE);
            holder.btnDelete.setVisibility(View.GONE);
            holder.tvStatus.setText("Registered");
            holder.tvStatus.setBackgroundResource(R.drawable.badge_active);
        } else if (item.getType().equals("route")) {
            holder.tvStatus.setText("Active");
            holder.btnEdit.setVisibility(View.VISIBLE);
            holder.btnDelete.setVisibility(View.VISIBLE);
        } else {
            holder.tvStatus.setText("Active");
            holder.btnEdit.setVisibility(View.VISIBLE);
            holder.btnDelete.setVisibility(View.VISIBLE);
        }

        holder.btnEdit.setOnClickListener(v -> listener.onEdit(item));
        holder.btnDelete.setOnClickListener(v -> listener.onDelete(item));
    }

    @Override
    public int getItemCount() { return items.size(); }

    static class AdminViewHolder extends RecyclerView.ViewHolder {
        TextView tvAvatar, tvItemName, tvItemEmail, tvItemDetail1,
                tvItemDetail2, tvItemDetail3, tvStatus;
        Button btnEdit, btnDelete;

        AdminViewHolder(@NonNull View itemView) {
            super(itemView);
            tvAvatar      = itemView.findViewById(R.id.tvAvatar);
            tvItemName    = itemView.findViewById(R.id.tvItemName);
            tvItemEmail   = itemView.findViewById(R.id.tvItemEmail);
            tvItemDetail1 = itemView.findViewById(R.id.tvItemDetail1);
            tvItemDetail2 = itemView.findViewById(R.id.tvItemDetail2);
            tvItemDetail3 = itemView.findViewById(R.id.tvItemDetail3);
            tvStatus      = itemView.findViewById(R.id.tvStatus);
            btnEdit       = itemView.findViewById(R.id.btnEdit);
            btnDelete     = itemView.findViewById(R.id.btnDelete);
        }
    }
}