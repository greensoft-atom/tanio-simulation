using UnityEngine;

public class BulletMovement : MonoBehaviour
{
	public AllReferencesManager localReferencesManager;

	[HideInInspector]
	public int ID = -1;

	private float bulletTime = 5f;

	private float startTime;

	private float speed;

	private float endSpeed;

	private float startSpeed;

	private float timePassed;

	private Transform thisTr;

	private void Awake()
	{
		thisTr = GetComponent<Transform>();
	}

	public void Init(float endSpeed)
	{
		startTime = Time.time;
		this.endSpeed = endSpeed;
		speed = endSpeed + 10f;
		startSpeed = speed;
		timePassed = 0f;
	}

	public void NextMove()
	{
		timePassed += Time.deltaTime;
		speed = Mathf.Lerp(startSpeed, endSpeed, timePassed / (bulletTime / 6f));
		if (Time.time - startTime <= bulletTime)
		{
			thisTr.Translate(Vector3.forward * speed * Time.deltaTime);
		}
		else
		{
			DisableBullet();
		}
	}

	public void DisableBullet()
	{
		if (localReferencesManager != null)
		{
			if (AllReferencesManager.isMulti && localReferencesManager.isPlayer)
			{
				localReferencesManager.multiplayerController.Send_DisableBullet(ID);
			}
			else
			{
				base.gameObject.SetActive(value: false);
			}
		}
		else
		{
			base.gameObject.SetActive(value: false);
		}
	}
}
