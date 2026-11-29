package com.example.hoamanagementsystem.Model;


import com.example.hoamanagementsystem.utls.LocationKeyUtil;

public class LocationCheckerModel {

    private String userID;
    private String block;
    private String lot;
    private String street;
    private String phase;
    private String locationKey;

    public LocationCheckerModel() {}

    public LocationCheckerModel(String userID, String block, String lot, String street, String phase) {
        this.userID = userID;
        this.block = block;
        this.lot = lot;
        this.street = street;
        this.phase = phase;
        this.locationKey = LocationKeyUtil.buildKey(block, lot, street, phase);
    }

    public String getUserID() { return userID; }
    public void setUserID(String userID) { this.userID = userID; }

    public String getBlock() { return block; }
    public void setBlock(String block) { this.block = block; }

    public String getLot() { return lot; }
    public void setLot(String lot) { this.lot = lot; }

    public String getStreet() { return street; }
    public void setStreet(String street) { this.street = street; }

    public String getPhase() { return phase; }
    public void setPhase(String phase) { this.phase = phase; }

    public String getLocationKey() { return locationKey; }
    public void setLocationKey(String locationKey) { this.locationKey = locationKey; }
}