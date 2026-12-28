package android.car;
public class Car {
    public static Object manager; public static int created;
    public static Car createCar(android.content.Context c) { created++; return new Car(); }
    public Object getCarManager(String n) { return manager; }
    public void disconnect() {}
}
