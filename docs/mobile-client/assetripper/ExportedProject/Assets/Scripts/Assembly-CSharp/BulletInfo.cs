using UnityEngine;

public class BulletInfo
{
	public int ID = -1;

	public bool isMultiplayerBullet;

	public GameObject gameObject;

	public Transform transform;

	public Transform shadow;

	public BulletLogic bulletLogic;

	public BulletMovement bulletMovement;

	public BulletMovement_Singleplayer bulletMovement_Singleplayer;

	public BulletMovement_Multiplayer bulletMovement_Multiplayer;

	public BulletInfo(GameObject go, int ID)
	{
		this.ID = ID;
		gameObject = go;
		transform = gameObject.GetComponent<Transform>();
		shadow = transform.GetChild(0);
		bulletLogic = gameObject.GetComponent<BulletLogic>();
		bulletMovement = gameObject.GetComponent<BulletMovement>();
		bulletMovement_Singleplayer = gameObject.GetComponent<BulletMovement_Singleplayer>();
		bulletMovement_Multiplayer = gameObject.GetComponent<BulletMovement_Multiplayer>();
		if (bulletLogic != null)
		{
			bulletLogic.ID = ID;
		}
		if (bulletMovement_Multiplayer != null)
		{
			isMultiplayerBullet = true;
		}
	}
}
