package ezdlc.countermine.skinchanger;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class SkinEntry {
    private String id;
    private String name;
    private String texture;
    private boolean isDefault;
    private int elements;
}
